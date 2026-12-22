package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DormPiketAssignment
import com.example.data.model.PiketAreaCategory
import com.example.data.model.Student
import com.example.ui.theme.DanaBlue
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldDark
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer

internal val ExcelGreenHeader = EmeraldPrimary
internal val ExcelGreenDark = Color(0xFF1E293B)
internal val ExcelGreenLight = Color(0xFF334155)
internal val ExcelGridBorder = Color(0xFF475569)
internal val ExcelRowIndexBg = Color(0xFF1E293B)
internal val ExcelDoneRowBg = Color(0xFF0F172A)

@Composable
internal fun PiketActionToolbar(
    canManagePiket: Boolean,
    roleTitle: String,
    activeStudentCount: Int,
    roomCount: Int,
    rowCount: Int,
    wideTableMode: Boolean,
    onToggleWideMode: () -> Unit,
    onOpenAutoGenerate: () -> Unit,
    onOpenManualInput: () -> Unit,
    onOpenSwapDialog: () -> Unit,
    onOpenPrint: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("piket_management_control_card"),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, ExcelGridBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Strip sinkronisasi real-time data santri aktif
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Sync,
                        contentDescription = null,
                        tint = StatusSuccess,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Sinkron Data Santri: $activeStudentCount Aktif • $roomCount Kamar • $rowCount Slot",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (wideTableMode) ExcelGreenHeader.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, ExcelGridBorder),
                    modifier = Modifier
                        .clickable { onToggleWideMode() }
                        .testTag("piket_toggle_table_mode")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = if (wideTableMode) Icons.Default.ViewAgenda else Icons.Default.TableChart,
                            contentDescription = "Ubah Mode Tampilan",
                            tint = ExcelGreenHeader,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (wideTableMode) "Kartu" else "Tabel",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }

            if (canManagePiket) {
                // Baris Utama: Bagi Jadwal Otomatis + Cetak Jadwal Tempel (PDF A4/F4)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onOpenAutoGenerate,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ExcelGreenHeader,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1.05f)
                            .heightIn(min = 48.dp)
                            .testTag("piket_auto_generate_button")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Bagi Jadwal Otomatis",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = onOpenPrint,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DanaBlue,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("piket_print_button")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = "Cetak Poster PDF", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Cetak Tempel (A4/F4)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Baris Sekunder: Tambah Manual + Tukar Santri Antar Hari
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onOpenManualInput,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, ExcelGreenHeader),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 40.dp)
                            .testTag("piket_manual_add_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = ExcelGreenHeader, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Tambah Slot Manual",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = onOpenSwapDialog,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, GoldAccent),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 40.dp)
                            .testTag("piket_swap_student_button")
                    ) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Tukar / Pindah Hari",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "$roleTitle • Lihat Jadwal Piket & Roan Real-Time",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = onOpenPrint,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = DanaBlue,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .testTag("piket_print_button")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = "Cetak Poster", modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("PDF A4/F4", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ExcelFilterTag(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (selected) ExcelGreenHeader else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, if (selected) ExcelGreenHeader else ExcelGridBorder),
        modifier = modifier.clickable { onClick() }
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
internal fun SundayRoanCompactExcelNote(
    dormCount: Int,
    roanItems: List<DormPiketAssignment>
) {
    val totalParticipants = roanItems.flatMap { it.assignedStudents }.distinct().size

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sunday_roan_banner"),
        shape = RoundedCornerShape(10.dp),
        color = GoldDark.copy(alpha = 0.22f),
        border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.75f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Groups,
                contentDescription = null,
                tint = GoldAccent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "ROAN AKBAR MINGGUAN • AHAD PAGI (07.00 – 08.30 WIB)",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 11.sp,
                    color = GoldAccent
                )
                Text(
                    text = "${roanItems.size} Kelompok Kerja Bakti • $totalParticipants Santri Aktif ($dormCount Kamar/Asrama) • Lengkap Koordinator",
                    fontSize = 10.5.sp,
                    color = Color.White
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EasyReadablePiketRowCard(
    rowNumber: Int,
    item: DormPiketAssignment,
    showDayBadge: Boolean,
    canVerify: Boolean,
    canManage: Boolean,
    isInlineEditing: Boolean,
    allStudents: List<Student>,
    onToggleComplete: () -> Unit,
    onToggleInlineEdit: () -> Unit,
    onSaveInlineEdit: (roomName: String, assignedStudents: List<String>, areaTask: String) -> Unit,
    onOpenFullEditDialog: () -> Unit,
    onSwapStudent: (studentName: String) -> Unit = {},
    onDelete: () -> Unit,
    onReportViolation: (() -> Unit)? = null
) {
    val categoryColor = when (item.areaCategory) {
        PiketAreaCategory.ASRAMA -> ExcelGreenHeader
        PiketAreaCategory.TERAS -> DanaBlue
        PiketAreaCategory.KAMAR_MANDI -> Color(0xFF06B6D4)
        PiketAreaCategory.MASJID -> Color(0xFF10B981)
        PiketAreaCategory.DAPUR -> GoldAccent
        PiketAreaCategory.HALAMAN -> StatusSuccess
    }

    var quickRoomInput by remember(item.id, item.roomName, isInlineEditing) {
        mutableStateOf(item.roomName)
    }
    var quickStudentsText by remember(item.id, item.assignedStudents, isInlineEditing) {
        mutableStateOf(item.assignedStudents.joinToString(", "))
    }
    var quickTaskInput by remember(item.id, item.areaTask, isInlineEditing) {
        mutableStateOf(item.areaTask)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("piket_card_${item.id}"),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (item.isCompleted) ExcelDoneRowBg else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = if (isInlineEditing) 1.5.dp else 1.dp,
            color = when {
                isInlineEditing -> ExcelGreenHeader
                item.isSundayRoan -> GoldAccent.copy(alpha = 0.65f)
                item.isCompleted -> StatusSuccess.copy(alpha = 0.6f)
                else -> ExcelGridBorder
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, ExcelGridBorder)
                    ) {
                        Text(
                            text = if (item.isSundayRoan && item.roanGroupName.isNotBlank()) {
                                item.roanGroupName
                            } else {
                                "#$rowNumber"
                            },
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (item.isSundayRoan) GoldAccent else Color.White,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = categoryColor.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = item.areaCategory.badgeText,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = categoryColor,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }

                            if (showDayBadge || item.isSundayRoan) {
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = if (item.isSundayRoan) GoldDark.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = if (item.isSundayRoan) "07.00–08.30 WIB" else item.dayName,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (item.isSundayRoan) GoldAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(3.dp))

                        Text(
                            text = item.roomName,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (item.isCompleted) StatusSuccessContainer else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(
                        1.dp,
                        if (item.isCompleted) StatusSuccess else ExcelGridBorder
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .then(
                            if (canVerify) Modifier.clickable { onToggleComplete() } else Modifier
                        )
                        .testTag("toggle_piket_${item.id}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = if (item.isCompleted) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                            contentDescription = "Toggle Status Piket",
                            tint = if (item.isCompleted) StatusSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (item.isCompleted) "Selesai" else "Belum",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (item.isCompleted) StatusSuccess else Color.White
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Petugas Santri (${item.assignedStudents.size} Orang):",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = categoryColor
                        )
                        Text(
                            text = if (item.isSundayRoan && item.coordinatorName.isNotBlank() && item.coordinatorName != "-") {
                                "Koord: ${item.coordinatorName}"
                            } else {
                                "PJ: ${item.supervisorName}"
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (item.isSundayRoan) GoldAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 185.dp)
                        )
                    }

                    if (item.assignedStudents.isEmpty()) {
                        Text(
                            text = "Belum ada santri ditugaskan. Klik 'Bagi Jadwal Otomatis' atau 'Edit Cepat'.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            item.assignedStudents.forEach { studentName ->
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, ExcelGridBorder),
                                    modifier = if (canManage) {
                                        Modifier.clickable { onSwapStudent(studentName) }
                                    } else {
                                        Modifier
                                    }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Person,
                                            contentDescription = null,
                                            tint = categoryColor,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = studentName,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White
                                        )
                                        if (canManage) {
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Icon(
                                                imageVector = Icons.Default.SwapHoriz,
                                                contentDescription = "Tukar atau Pindah $studentName",
                                                tint = GoldAccent.copy(alpha = 0.85f),
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Checklist,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = item.areaTask,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            AnimatedVisibility(visible = isInlineEditing && canManage) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, ExcelGreenHeader),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Edit Cepat Jadwal Piket",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = ExcelGreenHeader
                        )

                        OutlinedTextField(
                            value = quickRoomInput,
                            onValueChange = { quickRoomInput = it },
                            label = { Text("Nama Area / Lokasi", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = quickStudentsText,
                            onValueChange = { quickStudentsText = it },
                            label = { Text("Nama Santri (Pisahkan dengan koma)", fontSize = 11.sp) },
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (allStudents.isNotEmpty()) {
                            Text(
                                text = "Santri Aktif (${allStudents.size}) — ketuk untuk tambah/hapus:",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                items(allStudents, key = { it.id }) { st ->
                                    val currentNames = quickStudentsText
                                        .split(",")
                                        .map { it.trim() }
                                        .filter { it.isNotEmpty() }
                                    val isSelected = currentNames.contains(st.fullName)
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            val updatedNames = if (isSelected) {
                                                currentNames - st.fullName
                                            } else {
                                                currentNames + st.fullName
                                            }
                                            quickStudentsText = updatedNames.joinToString(", ")
                                        },
                                        label = { Text(st.fullName, fontSize = 10.sp, color = Color.White) }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = quickTaskInput,
                            onValueChange = { quickTaskInput = it },
                            label = { Text("Rincian Tugas Kebersihan", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = onToggleInlineEdit) {
                                Text("Batal", fontSize = 11.sp)
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Button(
                                onClick = {
                                    val parsedStudents = quickStudentsText
                                        .split(",")
                                        .map { it.trim() }
                                        .filter { it.isNotEmpty() }
                                        .distinct()
                                    onSaveInlineEdit(quickRoomInput.trim(), parsedStudents, quickTaskInput.trim())
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ExcelGreenHeader),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Simpan Perubahan", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (canManage) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = onToggleInlineEdit,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = ExcelGreenHeader.copy(alpha = 0.18f),
                                contentColor = ExcelGreenHeader
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(
                                imageVector = if (isInlineEditing) Icons.Default.ExpandLess else Icons.Default.EditNote,
                                contentDescription = "Edit Cepat",
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isInlineEditing) "Tutup Edit" else "Edit Cepat",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        OutlinedButton(
                            onClick = onOpenFullEditDialog,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, ExcelGridBorder),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(34.dp)
                                .testTag("edit_piket_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Edit Lengkap",
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Ubah Detail",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }

                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("delete_piket_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Hapus Baris",
                            tint = StatusError,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (canVerify && !item.isCompleted && item.assignedStudents.isNotEmpty() && onReportViolation != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(
                        onClick = onReportViolation,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, StatusError.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusError),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("report_piket_violation_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Gavel,
                            contentDescription = "Catat Takzir Piket",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Catat Alpa Piket ke Takziran",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ExcelWideTableHeaderRow(
    showDayColumn: Boolean,
    canManage: Boolean
) {
    Column {
        Row(
            modifier = Modifier
                .background(ExcelRowIndexBg)
                .height(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExcelAlphaCell("#", width = 32.dp)
            if (showDayColumn) ExcelAlphaCell("A", width = 95.dp)
            ExcelAlphaCell(if (showDayColumn) "B" else "A", width = 105.dp)
            ExcelAlphaCell(if (showDayColumn) "C" else "B", width = 165.dp)
            ExcelAlphaCell(if (showDayColumn) "D" else "C", width = 185.dp)
            ExcelAlphaCell(if (showDayColumn) "E" else "D", width = 195.dp)
            ExcelAlphaCell(if (showDayColumn) "F" else "E", width = 130.dp)
            ExcelAlphaCell(if (showDayColumn) "G" else "F", width = 70.dp)
            if (canManage) {
                ExcelAlphaCell(if (showDayColumn) "H" else "G", width = 68.dp)
            }
        }
        HorizontalDivider(color = ExcelGridBorder, thickness = 1.dp)

        Row(
            modifier = Modifier
                .background(ExcelGreenHeader)
                .height(30.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExcelHeaderCell("No", width = 32.dp, align = TextAlign.Center)
            if (showDayColumn) {
                ExcelHeaderCell("Hari", width = 95.dp)
            }
            ExcelHeaderCell("Kategori Area", width = 105.dp)
            ExcelHeaderCell("Area Tugas / Kelompok", width = 165.dp)
            ExcelHeaderCell("Tugas Kebersihan", width = 185.dp)
            ExcelHeaderCell("Daftar Nama Santri", width = 195.dp)
            ExcelHeaderCell("Koordinator / PJ", width = 130.dp)
            ExcelHeaderCell("Status", width = 70.dp, align = TextAlign.Center)
            if (canManage) {
                ExcelHeaderCell("Aksi", width = 68.dp, align = TextAlign.Center)
            }
        }
        HorizontalDivider(color = ExcelGreenDark, thickness = 1.dp)
    }
}

@Composable
internal fun ExcelWideTableDataRow(
    rowNumber: Int,
    item: DormPiketAssignment,
    showDayColumn: Boolean,
    canVerify: Boolean,
    canManage: Boolean,
    onToggleComplete: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val rowBg = when {
        item.isCompleted -> ExcelDoneRowBg
        item.isSundayRoan -> MaterialTheme.colorScheme.surface
        rowNumber % 2 == 0 -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.surface
    }

    Column(
        modifier = Modifier
            .background(rowBg)
            .then(
                if (canManage) Modifier.clickable { onEdit() } else Modifier
            )
            .testTag("piket_card_${item.id}")
    ) {
        Row(
            modifier = Modifier.height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(32.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = rowNumber.toString(),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            ExcelVerticalCellDivider()

            if (showDayColumn) {
                ExcelDataTextCell(
                    text = item.dayName,
                    width = 95.dp,
                    fontWeight = FontWeight.Bold,
                    color = if (item.isSundayRoan) GoldAccent else Color.White
                )
                ExcelVerticalCellDivider()
            }

            ExcelDataTextCell(
                text = item.areaCategory.label,
                width = 105.dp,
                fontWeight = FontWeight.SemiBold,
                color = ExcelGreenHeader
            )
            ExcelVerticalCellDivider()

            ExcelDataTextCell(
                text = if (item.roanGroupName.isNotBlank()) "${item.roanGroupName}: ${item.roomName}" else item.roomName,
                width = 165.dp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            ExcelVerticalCellDivider()

            ExcelDataTextCell(
                text = item.areaTask,
                width = 185.dp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ExcelVerticalCellDivider()

            ExcelDataTextCell(
                text = item.assignedStudents.joinToString(", "),
                width = 195.dp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            )
            ExcelVerticalCellDivider()

            ExcelDataTextCell(
                text = if (item.isSundayRoan && item.coordinatorName.isNotBlank() && item.coordinatorName != "-") {
                    "Koord: ${item.coordinatorName}"
                } else {
                    item.supervisorName
                },
                width = 130.dp,
                color = if (item.isSundayRoan) GoldAccent else MaterialTheme.colorScheme.onSurfaceVariant
            )
            ExcelVerticalCellDivider()

            Box(
                modifier = Modifier
                    .width(70.dp)
                    .fillMaxHeight()
                    .then(
                        if (canVerify) Modifier.clickable { onToggleComplete() } else Modifier
                    )
                    .padding(vertical = 4.dp)
                    .testTag("toggle_piket_${item.id}"),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (item.isCompleted) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                        contentDescription = null,
                        tint = if (item.isCompleted) StatusSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = if (item.isCompleted) "OK" else "Belum",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (item.isCompleted) StatusSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (canManage) {
                ExcelVerticalCellDivider()
                Row(
                    modifier = Modifier
                        .width(68.dp)
                        .fillMaxHeight(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("edit_piket_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit",
                            tint = ExcelGreenHeader,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("delete_piket_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Hapus",
                            tint = Color(0xFFEF4444),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = ExcelGridBorder, thickness = 1.dp)
    }
}

@Composable
private fun ExcelAlphaCell(
    letter: String,
    modifier: Modifier = Modifier,
    width: Dp? = null
) {
    Box(
        modifier = (if (width != null) modifier.width(width) else modifier)
            .fillMaxHeight()
            .border(width = 0.5.dp, color = ExcelGridBorder),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = letter,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ExcelHeaderCell(
    title: String,
    modifier: Modifier = Modifier,
    width: Dp? = null,
    align: TextAlign = TextAlign.Start
) {
    Box(
        modifier = (if (width != null) modifier.width(width) else modifier)
            .fillMaxHeight()
            .border(width = 0.5.dp, color = ExcelGreenDark.copy(alpha = 0.6f))
            .padding(horizontal = 6.dp),
        contentAlignment = if (align == TextAlign.Center) Alignment.Center else Alignment.CenterStart
    ) {
        Text(
            text = title,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = align
        )
    }
}

@Composable
private fun ExcelDataTextCell(
    text: String,
    width: Dp,
    fontWeight: FontWeight = FontWeight.Normal,
    color: Color = Color(0xFFF8FAFC)
) {
    Box(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .padding(horizontal = 6.dp, vertical = 6.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = fontWeight,
            color = color,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ExcelVerticalCellDivider() {
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .width(1.dp)
            .background(ExcelGridBorder)
    )
}
