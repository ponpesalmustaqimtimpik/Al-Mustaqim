package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DormPiketAssignment
import com.example.data.model.Gender
import com.example.data.model.PiketAreaCategory
import com.example.data.model.PiketAutoGenerator
import com.example.data.model.PiketBuildingFloor
import com.example.data.model.PiketPosterPaperSize
import com.example.data.model.Student
import com.example.ui.theme.DanaBlue
import com.example.ui.theme.GoldAccent
import com.example.util.PiketPosterPdfGenerator

@Composable
internal fun AutoGeneratePiketDialog(
    activeStudentCount: Int,
    roomCount: Int,
    onDismiss: () -> Unit,
    onConfirmGenerate: (
        includeKamarTidur: Boolean,
        includeTerasHalaman: Boolean,
        includeKamarMandi: Boolean,
        includeMasjid: Boolean,
        includeDapur: Boolean,
        onlySundayRoan: Boolean
    ) -> Unit
) {
    var includeKamarTidur by remember { mutableStateOf(true) }
    var includeTerasHalaman by remember { mutableStateOf(true) }
    var includeKamarMandi by remember { mutableStateOf(true) }
    var includeMasjid by remember { mutableStateOf(true) }
    var includeDapur by remember { mutableStateOf(true) }
    var onlySundayRoan by remember { mutableStateOf(false) }

    val selectedAreaCount = listOf(
        includeKamarTidur,
        includeTerasHalaman,
        includeKamarMandi,
        includeMasjid,
        includeDapur
    ).count { it }.coerceAtLeast(1)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = ExcelGreenHeader)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Bagi Jadwal Otomatis (Auto-Distribute)",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ExcelGreenHeader.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, ExcelGreenHeader.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Membagi $activeStudentCount santri aktif (dari $roomCount kamar/asrama) secara round-robin merata ke $selectedAreaCount area tugas tanpa duplikasi nama pada hari yang sama.",
                        fontSize = 11.sp,
                        color = Color.White,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                Text(
                    text = "Area Tugas Piket Harian (Senin – Sabtu) & Roan:",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                AreaToggleRow(
                    checked = includeKamarTidur,
                    label = "1. Kamar Tidur & Lemari",
                    onToggle = { includeKamarTidur = it }
                )
                AreaToggleRow(
                    checked = includeTerasHalaman,
                    label = "2. Teras & Halaman Asrama",
                    onToggle = { includeTerasHalaman = it }
                )
                AreaToggleRow(
                    checked = includeKamarMandi,
                    label = "3. Kamar Mandi & WC",
                    onToggle = { includeKamarMandi = it }
                )
                AreaToggleRow(
                    checked = includeMasjid,
                    label = "4. Masjid / Musholla",
                    onToggle = { includeMasjid = it }
                )
                AreaToggleRow(
                    checked = includeDapur,
                    label = "5. Dapur & Ruang Makan",
                    onToggle = { includeDapur = it }
                )

                HorizontalDivider()

                Text(
                    text = "Cakupan Pembagian:",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = !onlySundayRoan,
                        onClick = { onlySundayRoan = false },
                        label = {
                            Text("Piket Harian (Senin–Sabtu) + Roan Ahad (07.00–08.30)", fontSize = 11.sp)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    FilterChip(
                        selected = onlySundayRoan,
                        onClick = { onlySundayRoan = true },
                        label = {
                            Text("Khusus Roan Akbar Mingguan (Ahad 07.00–08.30)", fontSize = 11.sp)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val anyChecked = includeKamarTidur || includeTerasHalaman || includeKamarMandi || includeMasjid || includeDapur
                    onConfirmGenerate(
                        if (anyChecked) includeKamarTidur else true,
                        includeTerasHalaman,
                        includeKamarMandi,
                        includeMasjid,
                        includeDapur,
                        onlySundayRoan
                    )
                },
                enabled = activeStudentCount > 0,
                colors = ButtonDefaults.buttonColors(containerColor = ExcelGreenHeader),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_auto_generate_piket_button")
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Bagi Jadwal", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun AreaToggleRow(
    checked: Boolean,
    label: String,
    onToggle: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!checked) }
    ) {
        Checkbox(checked = checked, onCheckedChange = onToggle)
        Text(text = label, fontSize = 11.5.sp, color = Color.White)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ManualInputOrEditPiketDialog(
    initialItem: DormPiketAssignment?,
    defaultDay: String,
    activeStudents: List<Student>,
    onDismiss: () -> Unit,
    onSave: (DormPiketAssignment) -> Unit
) {
    val isEditMode = initialItem != null

    var dayName by remember { mutableStateOf(initialItem?.dayName ?: defaultDay) }
    var areaCategory by remember { mutableStateOf(initialItem?.areaCategory ?: PiketAreaCategory.ASRAMA) }
    var floorLevel by remember { mutableStateOf(initialItem?.floorLevel ?: PiketBuildingFloor.LANTAI_1) }
    var customLocationTitle by remember {
        mutableStateOf(initialItem?.roomName ?: areaCategory.label)
    }
    var areaTaskInput by remember {
        mutableStateOf(initialItem?.areaTask ?: areaCategory.defaultDescription)
    }
    var supervisorInput by remember {
        mutableStateOf(initialItem?.supervisorName ?: "Pengurus Kebersihan Asrama")
    }
    var coordinatorInput by remember {
        mutableStateOf(initialItem?.coordinatorName ?: "")
    }
    var roanGroupInput by remember {
        mutableStateOf(initialItem?.roanGroupName ?: "")
    }
    var selectedStudentsList by remember {
        mutableStateOf(
            initialItem?.assignedStudents ?: listOfNotNull(activeStudents.firstOrNull()?.fullName)
        )
    }
    var manualStudentNameInput by remember { mutableStateOf("") }

    val isRoanDay = dayName.contains("Minggu", ignoreCase = true) ||
        dayName.contains("Ahad", ignoreCase = true) ||
        dayName.contains("Ro'an", ignoreCase = true)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isEditMode) "Edit Jadwal Piket / Roan" else "Tambah Slot Jadwal Piket",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Pilih Hari:", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(PiketAutoGenerator.DAYS_OF_WEEK) { d ->
                        FilterChip(
                            selected = dayName == d,
                            onClick = { dayName = d },
                            label = { Text(d, fontSize = 11.sp) }
                        )
                    }
                }

                Text("Kategori Area Tugas:", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(PiketAutoGenerator.CORE_DAILY_AREAS) { cat ->
                        FilterChip(
                            selected = areaCategory == cat,
                            onClick = {
                                areaCategory = cat
                                if (!isEditMode) {
                                    customLocationTitle = cat.label
                                    areaTaskInput = cat.defaultDescription
                                }
                            },
                            label = { Text(cat.label, fontSize = 11.sp) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PiketBuildingFloor.entries.forEach { fl ->
                        FilterChip(
                            selected = floorLevel == fl,
                            onClick = { floorLevel = fl },
                            label = { Text(fl.shortLabel, fontSize = 11.sp) }
                        )
                    }
                }

                OutlinedTextField(
                    value = customLocationTitle,
                    onValueChange = { customLocationTitle = it },
                    label = { Text("Nama Area Tugas / Lokasi", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_piket_location_input")
                )

                OutlinedTextField(
                    value = areaTaskInput,
                    onValueChange = { areaTaskInput = it },
                    label = { Text("Rincian Tugas Kebersihan", fontSize = 11.sp) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_piket_task_input")
                )

                if (isRoanDay) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = roanGroupInput,
                            onValueChange = { roanGroupInput = it },
                            label = { Text("Kelompok Roan", fontSize = 11.sp) },
                            placeholder = { Text("Kelompok 1", fontSize = 10.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(0.9f)
                        )
                        OutlinedTextField(
                            value = coordinatorInput,
                            onValueChange = { coordinatorInput = it },
                            label = { Text("Koordinator", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1.1f)
                        )
                    }
                }

                Text(
                    text = "Petugas Santri (${selectedStudentsList.size} dipilih):",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )

                if (selectedStudentsList.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        selectedStudentsList.forEach { stName ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = ExcelGreenHeader.copy(alpha = 0.22f),
                                border = BorderStroke(1.dp, ExcelGreenHeader),
                                modifier = Modifier.clickable {
                                    selectedStudentsList = selectedStudentsList - stName
                                }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = stName,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Hapus Santri",
                                        tint = Color.White,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = manualStudentNameInput,
                        onValueChange = { manualStudentNameInput = it },
                        label = { Text("Tambah Nama Manual", fontSize = 11.sp) },
                        placeholder = { Text("Pisahkan dengan koma", fontSize = 10.sp) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("manual_student_name_input")
                    )
                    Button(
                        onClick = {
                            val names = manualStudentNameInput
                                .split(",")
                                .map { it.trim() }
                                .filter { it.isNotEmpty() }
                            if (names.isNotEmpty()) {
                                selectedStudentsList = (selectedStudentsList + names).distinct()
                                manualStudentNameInput = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ExcelGreenHeader),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("add_manual_student_button")
                    ) {
                        Text("+ Tambah", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (activeStudents.isNotEmpty()) {
                    Text(
                        text = "Daftar Santri Aktif (${activeStudents.size} Santri — ketuk pilih/lepas):",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(activeStudents, key = { it.id }) { st ->
                            val isChosen = selectedStudentsList.contains(st.fullName)
                            FilterChip(
                                selected = isChosen,
                                onClick = {
                                    selectedStudentsList = if (isChosen) {
                                        selectedStudentsList - st.fullName
                                    } else {
                                        selectedStudentsList + st.fullName
                                    }
                                },
                                label = { Text(st.fullName, fontSize = 11.sp, color = Color.White) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = supervisorInput,
                    onValueChange = { supervisorInput = it },
                    label = { Text("PJ / Pengurus Pengawas", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val pendingManualNames = manualStudentNameInput
                        .split(",")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                    val finalStudents = (selectedStudentsList + pendingManualNames)
                        .distinct()
                    val activeByName = activeStudents.associateBy { it.fullName.trim().lowercase() }
                    val matchedIds = finalStudents.mapNotNull { activeByName[it.lowercase()]?.id }
                    val resolvedGender = finalStudents
                        .mapNotNull { activeByName[it.lowercase()] }
                        .let { list ->
                            if (list.isNotEmpty() && list.count { it.gender == Gender.PUTRI } > list.size / 2) {
                                Gender.PUTRI
                            } else {
                                initialItem?.gender ?: Gender.PUTRA
                            }
                        }

                    val saved = DormPiketAssignment(
                        id = initialItem?.id ?: "piket_manual_${System.currentTimeMillis()}",
                        dayName = dayName,
                        roomName = customLocationTitle.trim().ifEmpty { areaCategory.label },
                        gender = resolvedGender,
                        areaTask = areaTaskInput.ifBlank { areaCategory.defaultDescription },
                        assignedStudents = finalStudents,
                        assignedStudentIds = matchedIds,
                        supervisorName = supervisorInput.ifBlank { "Pengurus Kebersihan Asrama" },
                        isCompleted = initialItem?.isCompleted ?: false,
                        areaCategory = areaCategory,
                        floorLevel = floorLevel,
                        dormName = initialItem?.dormName ?: areaCategory.label,
                        roomNumberLabel = if (isRoanDay) {
                            "${roanGroupInput.ifBlank { "Kelompok Roan" }} • ${PiketAutoGenerator.SUNDAY_ROAN_TIME_WINDOW}"
                        } else {
                            areaCategory.label
                        },
                        roomsPerDorm = initialItem?.roomsPerDorm ?: 1,
                        isSundayRoan = isRoanDay,
                        isAutoGenerated = false,
                        coordinatorName = if (isRoanDay) {
                            coordinatorInput.trim().ifBlank { finalStudents.firstOrNull() ?: "-" }
                        } else {
                            coordinatorInput.trim()
                        },
                        roanGroupName = if (isRoanDay) roanGroupInput.trim().ifBlank { "Kelompok Roan" } else "",
                        scheduleTimeWindow = if (isRoanDay) {
                            PiketAutoGenerator.SUNDAY_ROAN_TIME_WINDOW
                        } else {
                            PiketAutoGenerator.DAILY_PIKET_TIME_WINDOW
                        },
                        updatedAt = System.currentTimeMillis()
                    )
                    onSave(saved)
                },
                colors = ButtonDefaults.buttonColors(containerColor = ExcelGreenHeader),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("save_manual_piket_button")
            ) {
                Text(if (isEditMode) "Simpan" else "Tambah", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Batal")
            }
        }
    )
}

@Composable
internal fun SwapStudentPiketDialog(
    allSchedules: List<DormPiketAssignment>,
    initialSourceSlotId: String?,
    initialStudentName: String?,
    onDismiss: () -> Unit,
    onConfirmSwapOrMove: (
        sourceSlotId: String,
        studentName: String,
        targetSlotId: String,
        targetStudentToSwap: String?
    ) -> Unit
) {
    val nonEmptySlots = remember(allSchedules) {
        allSchedules.filter { it.assignedStudents.isNotEmpty() }
    }
    var selectedSourceSlotId by remember(initialSourceSlotId, nonEmptySlots) {
        mutableStateOf(
            initialSourceSlotId?.takeIf { id -> nonEmptySlots.any { it.id == id } }
                ?: nonEmptySlots.firstOrNull()?.id.orEmpty()
        )
    }
    val sourceSlot = nonEmptySlots.find { it.id == selectedSourceSlotId }

    var selectedStudentName by remember(selectedSourceSlotId, initialStudentName) {
        mutableStateOf(
            initialStudentName?.takeIf { sourceSlot?.assignedStudents?.contains(it) == true }
                ?: sourceSlot?.assignedStudents?.firstOrNull().orEmpty()
        )
    }

    val targetCandidates = remember(allSchedules, selectedSourceSlotId) {
        allSchedules.filter { it.id != selectedSourceSlotId }
    }
    var selectedTargetDay by remember(targetCandidates) {
        mutableStateOf(
            targetCandidates.firstOrNull { !it.dayName.equals(sourceSlot?.dayName, ignoreCase = true) }?.dayName
                ?: targetCandidates.firstOrNull()?.dayName.orEmpty()
        )
    }
    val targetSlotsForDay = remember(targetCandidates, selectedTargetDay) {
        targetCandidates.filter { it.dayName == selectedTargetDay }
    }
    var selectedTargetSlotId by remember(targetSlotsForDay) {
        mutableStateOf(targetSlotsForDay.firstOrNull()?.id.orEmpty())
    }
    val targetSlot = targetSlotsForDay.find { it.id == selectedTargetSlotId }

    // null = Pindah saja; non-null = Tukar posisi (Swap) dengan santri tersebut
    var selectedTargetSwapStudent by remember(selectedTargetSlotId) {
        mutableStateOf<String?>(null)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = GoldAccent)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Tukar / Pindah Santri Antar Hari", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (nonEmptySlots.isEmpty() || targetCandidates.isEmpty()) {
                    Text(
                        text = "Belum cukup jadwal untuk ditukar. Klik 'Bagi Jadwal Otomatis' terlebih dahulu.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text("1. Slot Asal:", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = ExcelGreenHeader)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(nonEmptySlots, key = { it.id }) { slot ->
                            FilterChip(
                                selected = slot.id == selectedSourceSlotId,
                                onClick = {
                                    selectedSourceSlotId = slot.id
                                    selectedStudentName = slot.assignedStudents.firstOrNull().orEmpty()
                                },
                                label = {
                                    Text("${slot.dayName} • ${slot.areaCategory.badgeText}", fontSize = 10.5.sp)
                                }
                            )
                        }
                    }

                    if (sourceSlot != null) {
                        Text("2. Pilih Santri yang Dipindah / Ditukar:", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(sourceSlot.assignedStudents) { stName ->
                                FilterChip(
                                    selected = selectedStudentName == stName,
                                    onClick = { selectedStudentName = stName },
                                    label = { Text(stName, fontSize = 11.sp, color = Color.White) }
                                )
                            }
                        }
                    }

                    HorizontalDivider()

                    Text("3. Pilih Hari & Area Tujuan:", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = GoldAccent)
                    val availableTargetDays = remember(targetCandidates) {
                        targetCandidates.map { it.dayName }.distinct()
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(availableTargetDays) { d ->
                            FilterChip(
                                selected = selectedTargetDay == d,
                                onClick = { selectedTargetDay = d },
                                label = { Text(d, fontSize = 10.5.sp) }
                            )
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(targetSlotsForDay, key = { it.id }) { slot ->
                            FilterChip(
                                selected = slot.id == selectedTargetSlotId,
                                onClick = { selectedTargetSlotId = slot.id },
                                label = { Text(slot.roomName, fontSize = 10.5.sp) }
                            )
                        }
                    }

                    if (targetSlot != null) {
                        Text("4. Mode Penyesuaian:", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                FilterChip(
                                    selected = selectedTargetSwapStudent == null,
                                    onClick = { selectedTargetSwapStudent = null },
                                    label = { Text("Pindah Saja (Tanpa Tukar)", fontSize = 10.5.sp) }
                                )
                            }
                            items(targetSlot.assignedStudents) { candidate ->
                                FilterChip(
                                    selected = selectedTargetSwapStudent == candidate,
                                    onClick = { selectedTargetSwapStudent = candidate },
                                    label = { Text("Tukar dgn $candidate", fontSize = 10.5.sp, color = Color.White) }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (selectedSourceSlotId.isNotBlank() && selectedStudentName.isNotBlank() && selectedTargetSlotId.isNotBlank()) {
                        onConfirmSwapOrMove(
                            selectedSourceSlotId,
                            selectedStudentName,
                            selectedTargetSlotId,
                            selectedTargetSwapStudent
                        )
                    }
                },
                enabled = selectedSourceSlotId.isNotBlank() &&
                    selectedStudentName.isNotBlank() &&
                    selectedTargetSlotId.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = ExcelGreenHeader),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_swap_student_piket_btn")
            ) {
                Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (selectedTargetSwapStudent != null) "Tukar & Simpan" else "Pindah & Simpan",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Batal")
            }
        }
    )
}

@Composable
internal fun PrintPiketScheduleDialog(
    activeStudentCount: Int,
    dailyScheduleCount: Int,
    roanScheduleCount: Int,
    onDismiss: () -> Unit,
    onPrintPosterDirect: (paperSize: PiketPosterPaperSize, periodLabel: String) -> Unit,
    onOpenPosterPdf: (paperSize: PiketPosterPaperSize, periodLabel: String) -> Unit,
    onSharePosterPdf: (paperSize: PiketPosterPaperSize, periodLabel: String) -> Unit
) {
    var selectedPaperSize by remember { mutableStateOf(PiketPosterPaperSize.A4) }
    var periodLabelInput by remember { mutableStateOf(PiketPosterPdfGenerator.defaultPeriodLabel()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Print, contentDescription = null, tint = DanaBlue)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Cetak Jadwal Tempel (PDF A4/F4)", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = DanaBlue.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, DanaBlue.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "Poster Resmi Papan Pengumuman Asrama",
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp,
                            color = Color.White
                        )
                        Text(
                            text = "• Kop Resmi PP Al-Mustaqim Timpik\n" +
                                "• Tabel 1: Piket Harian Senin–Sabtu ($dailyScheduleCount slot)\n" +
                                "• Tabel 2: Roan Akbar Ahad 07.00–08.30 ($roanScheduleCount kelompok)\n" +
                                "• Kotak Tata Tertib, Sanksi Edukatif & Blok Tanda Tangan ($activeStudentCount Santri Aktif)",
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text("Ukuran Kertas Cetak Tempel:", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PiketPosterPaperSize.entries.forEach { size ->
                        FilterChip(
                            selected = selectedPaperSize == size,
                            onClick = { selectedPaperSize = size },
                            label = {
                                Column(modifier = Modifier.padding(vertical = 2.dp)) {
                                    Text(size.label, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text(size.dimensionsMm, fontSize = 9.5.sp)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("poster_paper_size_${size.name.lowercase()}")
                        )
                    }
                }

                OutlinedTextField(
                    value = periodLabelInput,
                    onValueChange = { periodLabelInput = it },
                    label = { Text("Periode / Bulan Berlaku", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("poster_period_input")
                )

                val resolvedPeriod = periodLabelInput.trim().ifBlank { PiketPosterPdfGenerator.defaultPeriodLabel() }

                Button(
                    onClick = { onPrintPosterDirect(selectedPaperSize, resolvedPeriod) },
                    colors = ButtonDefaults.buttonColors(containerColor = ExcelGreenHeader),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("confirm_print_direct_button")
                ) {
                    Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Print Langsung (${selectedPaperSize.shortLabel} • Wi-Fi/BT)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onOpenPosterPdf(selectedPaperSize, resolvedPeriod) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("open_piket_pdf_button")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Buka PDF", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { onSharePosterPdf(selectedPaperSize, resolvedPeriod) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("share_piket_pdf_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Kirim WA", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Tutup")
            }
        }
    )
}
