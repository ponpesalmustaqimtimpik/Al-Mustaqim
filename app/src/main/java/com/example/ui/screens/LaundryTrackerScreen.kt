package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.*
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LaundryTrackerScreen(
    laundryItems: List<LaundryItem>,
    students: List<Student>,
    currentUser: UserProfile,
    onUpdateLaundryStatus: (itemId: String, newStatus: LaundryStatus) -> Unit,
    onAddLaundryItem: (LaundryItem) -> Unit
) {
    var selectedTab by remember { mutableStateOf(0) } // 0: Antrian, 1: Proses, 2: Siap Diambil, 3: Selesai
    var showAddDialog by remember { mutableStateOf(false) }

    val currentTabStatus = when (selectedTab) {
        0 -> LaundryStatus.ANTRIAN
        1 -> LaundryStatus.PROSES
        2 -> LaundryStatus.SIAP_DIAMBIL
        else -> LaundryStatus.SELESAI
    }

    val baseLaundryList = remember(laundryItems, currentUser) {
        if ((currentUser.role == UserRole.GUARDIAN || currentUser.role == UserRole.STUDENT) && !currentUser.linkedStudentId.isNullOrBlank()) {
            laundryItems.filter { it.studentId == currentUser.linkedStudentId }
        } else {
            laundryItems
        }
    }

    val filteredItems = remember(baseLaundryList, currentTabStatus) {
        baseLaundryList.filter { it.status == currentTabStatus }
    }

    Scaffold(
        floatingActionButton = {
            if (currentUser.role.canManageLaundry) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    containerColor = EmeraldPrimary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("add_laundry_fab")
                ) {
                    Row(modifier = Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.LocalLaundryService, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("+ Cucian", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                // Header Info Banner
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = EmeraldContainer)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(EmeraldPrimary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.DryCleaning, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Laundry Asrama",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp,
                                color = EmeraldPrimary
                            )
                            Text(
                                text = "Total ${baseLaundryList.size} kantong cucian santri",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                // TabRow (Antrian, Proses, Siap Diambil, Selesai) — mengikuti scroll
                PrimaryTabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = {
                            Text(
                                "Antrian (${baseLaundryList.count { it.status == LaundryStatus.ANTRIAN }})",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = {
                            Text(
                                "Proses (${baseLaundryList.count { it.status == LaundryStatus.PROSES }})",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = {
                            Text(
                                "Siap (${baseLaundryList.count { it.status == LaundryStatus.SIAP_DIAMBIL }})",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    )
                    Tab(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        text = {
                            Text(
                                "Selesai (${baseLaundryList.count { it.status == LaundryStatus.SELESAI }})",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    )
                }
            }

            // List Items Cucian
            if (filteredItems.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Inbox, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(48.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Tidak ada cucian di kategori ${currentTabStatus.title} saat ini.",
                                fontSize = 13.sp,
                                color = Color.Gray
                            )
                        }
                    }
                }
            } else {
                items(filteredItems, key = { it.id }) { item ->
                    LaundryItemCard(
                        item = item,
                        currentUserRole = currentUser.role,
                        onUpdateStatus = { nextStatus ->
                            onUpdateLaundryStatus(item.id, nextStatus)
                        }
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AddLaundryDialog(
            students = students,
            onDismiss = { showAddDialog = false },
            onSubmit = { newItem ->
                onAddLaundryItem(newItem)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun LaundryItemCard(
    item: LaundryItem,
    currentUserRole: UserRole,
    onUpdateStatus: (LaundryStatus) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("laundry_card_${item.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(2.dp)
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
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = EmeraldContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.ConfirmationNumber, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Kantong ${item.bagCode}",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp,
                            color = EmeraldPrimary
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = when (item.status) {
                        LaundryStatus.ANTRIAN -> StatusWarningContainer
                        LaundryStatus.PROSES -> StatusInfoContainer
                        LaundryStatus.SIAP_DIAMBIL -> StatusSuccessContainer
                        LaundryStatus.SELESAI -> MaterialTheme.colorScheme.surfaceVariant
                    }
                ) {
                    Text(
                        text = item.status.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = when (item.status) {
                            LaundryStatus.ANTRIAN -> StatusWarning
                            LaundryStatus.PROSES -> DanaBlue
                            LaundryStatus.SIAP_DIAMBIL -> StatusSuccess
                            LaundryStatus.SELESAI -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Column {
                Text(
                    text = item.studentName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Text(
                    text = "${item.className} • ${item.roomName}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text("Berat Cucian:", fontSize = 10.sp, color = Color.Gray)
                    Text("${item.weightKg} Kg", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                Column {
                    Text("Estimasi Selesai:", fontSize = 10.sp, color = Color.Gray)
                    Text(item.estimatedFinishedDate, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                }
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Rincian Pakaian: ${item.itemDetails}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(8.dp)
                )
            }

            // Tombol Update Status (Hanya untuk Petugas Laundry / Pengurus / Admin / Bendahara)
            if (currentUserRole.canManageLaundry) {
                val nextStatus = when (item.status) {
                    LaundryStatus.ANTRIAN -> LaundryStatus.PROSES
                    LaundryStatus.PROSES -> LaundryStatus.SIAP_DIAMBIL
                    LaundryStatus.SIAP_DIAMBIL -> LaundryStatus.SELESAI
                    LaundryStatus.SELESAI -> LaundryStatus.SELESAI
                }

                if (item.status != LaundryStatus.SELESAI) {
                    Button(
                        onClick = { onUpdateStatus(nextStatus) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Update, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Update Status → ${nextStatus.title}", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun AddLaundryDialog(
    students: List<Student>,
    onDismiss: () -> Unit,
    onSubmit: (LaundryItem) -> Unit
) {
    var selectedStudentId by remember { mutableStateOf(students.firstOrNull()?.id ?: "") }
    var bagCodeState by remember { mutableStateOf("K-0" + (10..99).random()) }
    var weightState by remember { mutableStateOf("4.0") }
    var detailsState by remember { mutableStateOf("3 Sarung, 4 Koko, 3 Kaos, 2 Handuk") }

    val selectedStudent = students.find { it.id == selectedStudentId } ?: students.firstOrNull()

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Penerimaan Cucian Baru", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = EmeraldPrimary)

                Text("Pilih Santri:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                var expandedStudentMenu by remember { mutableStateOf(false) }
                Box {
                    OutlinedButton(
                        onClick = { expandedStudentMenu = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(selectedStudent?.fullName ?: "Pilih Santri", fontSize = 13.sp)
                    }
                    DropdownMenu(expanded = expandedStudentMenu, onDismissRequest = { expandedStudentMenu = false }) {
                        students.forEach { st ->
                            DropdownMenuItem(
                                text = { Text("${st.fullName} (${st.className})") },
                                onClick = {
                                    selectedStudentId = st.id
                                    expandedStudentMenu = false
                                }
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = bagCodeState,
                        onValueChange = { bagCodeState = it },
                        label = { Text("Kode Kantong") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = weightState,
                        onValueChange = { weightState = it },
                        label = { Text("Berat (Kg)") },
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = detailsState,
                    onValueChange = { detailsState = it },
                    label = { Text("Rincian Pakaian Santri") },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Batal") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (selectedStudent != null && detailsState.isNotBlank()) {
                                val wibZone = java.util.TimeZone.getTimeZone("Asia/Jakarta")
                                val idLocale = java.util.Locale.forLanguageTag("id-ID")
                                val receivedLabel = "${com.example.data.repository.SimpRepository.currentDateFormatted()}, ${com.example.util.AttendanceTimeWindowHelper.formatCurrentWibTime()}"
                                val tomorrowCal = java.util.Calendar.getInstance(wibZone).apply {
                                    add(java.util.Calendar.DAY_OF_YEAR, 1)
                                }
                                val tomorrowFmt = java.text.SimpleDateFormat("dd MMM yyyy", idLocale).apply {
                                    timeZone = wibZone
                                }
                                val estimatedLabel = "${tomorrowFmt.format(tomorrowCal.time)}, 17:00 WIB"
                                val item = LaundryItem(
                                    id = "lnd_${System.currentTimeMillis().toString().takeLast(6)}",
                                    bagCode = bagCodeState,
                                    studentId = selectedStudent.id,
                                    studentName = selectedStudent.fullName,
                                    studentNis = selectedStudent.nis,
                                    className = selectedStudent.className,
                                    roomName = selectedStudent.roomName,
                                    weightKg = weightState.toDoubleOrNull() ?: 4.0,
                                    itemDetails = detailsState,
                                    receivedDate = receivedLabel,
                                    estimatedFinishedDate = estimatedLabel,
                                    status = LaundryStatus.ANTRIAN
                                )
                                onSubmit(item)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                    ) {
                        Text("Simpan Cucian")
                    }
                }
            }
        }
    }
}
