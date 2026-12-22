package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DormManagementScreen(
    currentUser: UserProfile,
    dormRooms: List<DormRoom>,
    students: List<Student>,
    onMoveStudentRoom: (studentId: String, targetRoomId: String, reason: String) -> Unit,
    onAddRoom: (DormRoom) -> Unit = {},
    onNavigateBack: () -> Unit = {}
) {
    val context = LocalContext.current
    var selectedGenderFilter by remember { mutableStateOf<Gender?>(null) } // null = Semua
    var selectedKomplekFilter by remember { mutableStateOf("Semua") }

    // List of unique complexes
    val complexes = remember(dormRooms) {
        listOf("Semua") + dormRooms.map { it.namaGedung }.distinct()
    }

    // Filtered rooms
    val filteredRooms = remember(dormRooms, selectedGenderFilter, selectedKomplekFilter) {
        dormRooms.filter { room ->
            (selectedGenderFilter == null || room.gender == selectedGenderFilter) &&
            (selectedKomplekFilter == "Semua" || room.namaGedung.equals(selectedKomplekFilter, ignoreCase = true))
        }
    }

    // Modal state: Lihat Santri di Kamar
    var viewingRoomStudents by remember { mutableStateOf<DormRoom?>(null) }

    // Modal state: Pindah Kamar Santri
    var showMoveRoomDialog by remember { mutableStateOf(false) }
    var selectedStudentToMove by remember { mutableStateOf<Student?>(null) }
    var targetRoomForMove by remember { mutableStateOf<DormRoom?>(null) }
    var moveReason by remember { mutableStateOf("Pemerataan kapasitas kamar santri") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepNavyBackground)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                // Inline Compact Header (tanpa duplikasi TopAppBar)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SlateCardSurface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, BorderDark),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier.testTag("dorm_management_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali", tint = Color.White)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Manajemen Asrama & Kamar",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "Monitoring Keterisian Kamar • Mutasi Asrama Santri",
                                fontSize = 11.sp,
                                color = TextBlueGrey
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                // 1. Total Kapasitas & Ringkasan Asrama
                val totalCapacity = dormRooms.sumOf { it.kapasitasMaksimal }
                val totalOccupants = countTotalAssignedOccupants(dormRooms, students)
                val overallPercent = if (totalCapacity > 0) ((totalOccupants * 100) / totalCapacity) else 0

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SlateCardSurface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, BorderDark),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Hotel, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Status Keterisian Asrama", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextWhitePrimary)
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = EmeraldPrimary.copy(alpha = 0.15f),
                                border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary)
                            ) {
                                Text(
                                    text = "$overallPercent% Terisi",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Linear progress indicator
                        LinearProgressIndicator(
                            progress = { (totalOccupants.toFloat() / totalCapacity.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = if (overallPercent >= 90) StatusError else if (overallPercent >= 75) GoldAccent else EmeraldPrimary,
                            trackColor = Color(0xFF1E293B)
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Total Terisi: $totalOccupants Santri", fontSize = 11.sp, color = TextBlueGrey)
                            Text("Kapasitas Penuh: $totalCapacity Santri (${dormRooms.size} Kamar)", fontSize = 11.sp, color = TextBlueGrey)
                        }
                    }
                }
            }

            // 2. Filter Gender & Komplek Asrama
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Filter Gender
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = selectedGenderFilter == null,
                            onClick = { selectedGenderFilter = null },
                            label = { Text("Semua Asrama", fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldPrimary,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("filter_dorm_all")
                        )
                        FilterChip(
                            selected = selectedGenderFilter == Gender.PUTRA,
                            onClick = { selectedGenderFilter = Gender.PUTRA },
                            label = { Text("Asrama Putra", fontSize = 11.sp) },
                            leadingIcon = { Icon(Icons.Default.Male, contentDescription = null, modifier = Modifier.size(14.dp)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF1E3A8A),
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("filter_dorm_putra")
                        )
                        FilterChip(
                            selected = selectedGenderFilter == Gender.PUTRI,
                            onClick = { selectedGenderFilter = Gender.PUTRI },
                            label = { Text("Asrama Putri", fontSize = 11.sp) },
                            leadingIcon = { Icon(Icons.Default.Female, contentDescription = null, modifier = Modifier.size(14.dp)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF9D174D),
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("filter_dorm_putri")
                        )
                    }

                    // Filter Komplek Gedung
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(complexes) { komplek ->
                            val isSelected = selectedKomplekFilter == komplek
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSelected) CyberOrangePrimary.copy(alpha = 0.2f) else SlateCardSurface,
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    if (isSelected) CyberOrangePrimary else BorderDark
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { selectedKomplekFilter = komplek }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = komplek,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) CyberOrangePrimary else TextWhitePrimary
                                )
                            }
                        }
                    }
                }
            }

            // 3. Header Grid Kamar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "DAFTAR KAMAR ASRAMA (${filteredRooms.size} KAMAR)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = GoldAccent,
                        letterSpacing = 0.8.sp
                    )
                    Button(
                        onClick = {
                            selectedStudentToMove = students.firstOrNull()
                            targetRoomForMove = dormRooms.firstOrNull()
                            showMoveRoomDialog = true
                        },
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = CyberOrangePrimary),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("open_move_room_dialog_btn")
                    ) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Pindah Kamar Santri", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // 4. Kartu Visual Kamar Asrama
            if (filteredRooms.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Tidak ada kamar sesuai filter.", fontSize = 12.sp, color = TextBlueGrey)
                    }
                }
            } else {
                items(filteredRooms) { room ->
                    val roomOccupants = remember(students, room) {
                        findOccupantsForRoom(room, students)
                    }
                    val currentCount = roomOccupants.size
                    val maxCap = room.kapasitasMaksimal
                    val occupancyRatio = if (maxCap > 0) currentCount.toFloat() / maxCap.toFloat() else 0f
                    val occupancyPercent = (occupancyRatio * 100).toInt()
                    val isFull = currentCount >= maxCap

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SlateCardSurface,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (isFull) StatusError.copy(alpha = 0.7f) else BorderDark
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dorm_room_card_${room.id}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            // Row 1: Nama Kamar, Gedung & Badge Gender
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = room.namaKamar,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextWhitePrimary
                                    )
                                    Text(
                                        text = "${room.namaGedung} • ${room.description.ifBlank { "Asrama Santri" }}",
                                        fontSize = 11.sp,
                                        color = TextBlueGrey
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (room.gender == Gender.PUTRA) Color(0xFF1E3A8A).copy(alpha = 0.3f) else Color(0xFF9D174D).copy(alpha = 0.3f),
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        if (room.gender == Gender.PUTRA) Color(0xFF3B82F6) else Color(0xFFEC4899)
                                    )
                                ) {
                                    Text(
                                        text = room.gender.label,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (room.gender == Gender.PUTRA) Color(0xFF93C5FD) else Color(0xFFF472B6),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Row 2: Ketua Kamar
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.AccountCircle, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Ketua Kamar: ${room.namaKetuaKamar.ifBlank { "Ust. Pembimbing Asrama" }}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = TextWhitePrimary
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Row 3: Progress Keterisian & Status
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Keterisian: $currentCount dari $maxCap Santri",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isFull) StatusError else TextWhitePrimary
                                )
                                Text(
                                    text = if (isFull) "Penuh (100%)" else "$occupancyPercent% Terisi (${maxCap - currentCount} Slot Kosong)",
                                    fontSize = 10.5.sp,
                                    color = if (isFull) StatusError else EmeraldPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            LinearProgressIndicator(
                                progress = { occupancyRatio.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = if (isFull) StatusError else if (occupancyPercent >= 75) GoldAccent else EmeraldPrimary,
                                trackColor = Color(0xFF1E293B)
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            // Row 4: Aksi Cepat
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { viewingRoomStudents = room },
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldPrimary),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("view_students_room_${room.id}")
                                ) {
                                    Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Lihat Santri ($currentCount)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }

                                Button(
                                    onClick = {
                                        targetRoomForMove = room
                                        selectedStudentToMove = students.firstOrNull()
                                        showMoveRoomDialog = true
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = if (isFull) TextBlueGrey else CyberOrangePrimary),
                                    enabled = !isFull,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("move_to_room_${room.id}")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Input, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (isFull) "Kamar Penuh" else "Masukkan Santri", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    // Modal: Daftar Santri di Kamar Ini
    if (viewingRoomStudents != null) {
        val targetRoom = viewingRoomStudents!!
        val roomOccupants = findOccupantsForRoom(targetRoom, students)

        AlertDialog(
            onDismissRequest = { viewingRoomStudents = null },
            title = {
                Column {
                    Text(
                        text = "Santri di ${targetRoom.namaKamar}",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "${targetRoom.namaGedung} • Total: ${roomOccupants.size}/${targetRoom.kapasitasMaksimal} Santri",
                        fontSize = 11.sp,
                        color = GoldAccent
                    )
                }
            },
            text = {
                if (roomOccupants.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                        Text("Belum ada santri ditempatkan di kamar ini.", fontSize = 11.sp, color = TextBlueGrey)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(roomOccupants) { st ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = DeepNavyBackground,
                                border = androidx.compose.foundation.BorderStroke(1.dp, BorderDark),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(EmeraldPrimary.copy(alpha = 0.2f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(st.fullName.take(1), fontWeight = FontWeight.Bold, color = EmeraldPrimary, fontSize = 12.sp)
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(st.fullName, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextWhitePrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("NIS: ${st.nis} • Kelas: ${st.className}", fontSize = 10.sp, color = TextBlueGrey)
                                        }
                                    }

                                    // Tombol Cepat Pindahkan Santri Ini ke Kamar Lain
                                    IconButton(
                                        onClick = {
                                            viewingRoomStudents = null
                                            selectedStudentToMove = st
                                            targetRoomForMove = dormRooms.firstOrNull { it.id != targetRoom.id }
                                            showMoveRoomDialog = true
                                        },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = "Pindah Kamar", tint = CyberOrangePrimary, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewingRoomStudents = null }) {
                    Text("Tutup", color = EmeraldPrimary, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = SlateCardSurface
        )
    }

    // Modal: Pindah Kamar Santri
    if (showMoveRoomDialog) {
        var studentDropdownExpanded by remember { mutableStateOf(false) }
        var roomDropdownExpanded by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showMoveRoomDialog = false },
            title = {
                Text(
                    text = "Mutasi / Pindah Kamar Santri",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Pilih santri dan kamar asrama tujuan untuk memperbarui data penempatan.",
                        fontSize = 11.sp,
                        color = TextBlueGrey
                    )

                    // 1. Selector Santri
                    Text("PILIH SANTRI:", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = GoldAccent)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = DeepNavyBackground,
                        border = androidx.compose.foundation.BorderStroke(1.dp, BorderDark),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { studentDropdownExpanded = true }
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = selectedStudentToMove?.fullName ?: "Pilih Santri...",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextWhitePrimary
                                )
                                Text(
                                    text = "Kamar Saat Ini: ${selectedStudentToMove?.roomName ?: "-"}",
                                    fontSize = 10.sp,
                                    color = TextBlueGrey
                                )
                            }
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = TextBlueGrey)
                        }
                    }

                    DropdownMenu(
                        expanded = studentDropdownExpanded,
                        onDismissRequest = { studentDropdownExpanded = false }
                    ) {
                        students.forEach { st ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(st.fullName, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        Text("NIS: ${st.nis} • Saat ini di: ${st.roomName}", fontSize = 10.sp, color = TextBlueGrey)
                                    }
                                },
                                onClick = {
                                    selectedStudentToMove = st
                                    studentDropdownExpanded = false
                                }
                            )
                        }
                    }

                    // 2. Selector Kamar Tujuan
                    Text("KAMAR ASRAMA TUJUAN:", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = GoldAccent)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = DeepNavyBackground,
                        border = androidx.compose.foundation.BorderStroke(1.dp, BorderDark),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { roomDropdownExpanded = true }
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = targetRoomForMove?.namaKamar ?: "Pilih Kamar Tujuan...",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CyberOrangePrimary
                                )
                                Text(
                                    text = targetRoomForMove?.let { "${it.namaGedung} (${it.gender.label})" } ?: "-",
                                    fontSize = 10.sp,
                                    color = TextBlueGrey
                                )
                            }
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = TextBlueGrey)
                        }
                    }

                    DropdownMenu(
                        expanded = roomDropdownExpanded,
                        onDismissRequest = { roomDropdownExpanded = false }
                    ) {
                        dormRooms.forEach { rm ->
                            val currentOcc = findOccupantsForRoom(rm, students).size
                            val isFull = currentOcc >= rm.kapasitasMaksimal
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("${rm.namaKamar} (${rm.namaGedung})", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        Text(
                                            if (isFull) "PENUH" else "$currentOcc/${rm.kapasitasMaksimal}",
                                            fontSize = 11.sp,
                                            color = if (isFull) StatusError else EmeraldPrimary
                                        )
                                    }
                                },
                                enabled = !isFull,
                                onClick = {
                                    targetRoomForMove = rm
                                    roomDropdownExpanded = false
                                }
                            )
                        }
                    }

                    // 3. Alasan Mutasi
                    OutlinedTextField(
                        value = moveReason,
                        onValueChange = { moveReason = it },
                        label = { Text("Alasan Perpindahan Kamar", fontSize = 11.sp) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmeraldPrimary,
                            unfocusedBorderColor = BorderDark,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val st = selectedStudentToMove
                        val rm = targetRoomForMove
                        if (st != null && rm != null) {
                            onMoveStudentRoom(st.id, rm.id, moveReason)
                            showMoveRoomDialog = false
                        } else {
                            Toast.makeText(context, "Pilih santri dan kamar tujuan terlebih dahulu", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberOrangePrimary),
                    modifier = Modifier.testTag("submit_move_room_btn")
                ) {
                    Text("Konfirmasi Pindah", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showMoveRoomDialog = false }) {
                    Text("Batal", color = TextBlueGrey)
                }
            },
            containerColor = SlateCardSurface
        )
    }
}
