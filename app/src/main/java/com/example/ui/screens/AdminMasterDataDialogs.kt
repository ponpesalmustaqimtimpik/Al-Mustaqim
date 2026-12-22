package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.MadinClassConfig
import com.example.data.model.MadinWeeklyDaySlot
import com.example.data.model.MasterKitab
import com.example.data.model.MasterTeacher
import com.example.ui.theme.DanaBlue
import com.example.ui.theme.EmeraldPrimary

// DIALOG: EDIT SINGLE DAY SCHEDULE SLOT (SENIN - AHAD)
@Composable
fun EditMadinWeeklyDaySlotDialog(
    className: String,
    daySlot: MadinWeeklyDaySlot,
    availableTeachers: List<MasterTeacher>,
    availableKitabs: List<MasterKitab>,
    onDismiss: () -> Unit,
    onSaveSlot: (MadinWeeklyDaySlot) -> Unit
) {
    var asharSubject by remember { mutableStateOf(daySlot.asharSubject) }
    var asharKitab by remember { mutableStateOf(daySlot.asharKitab) }
    var asharTeacher by remember { mutableStateOf(daySlot.asharTeacher) }

    var maghribSubject by remember { mutableStateOf(daySlot.maghribSubject) }
    var maghribTeacher by remember { mutableStateOf(daySlot.maghribTeacher) }

    var isyaSubject by remember { mutableStateOf(daySlot.isyaSubject) }
    var isyaKitab by remember { mutableStateOf(daySlot.isyaKitab) }
    var isyaTeacher by remember { mutableStateOf(daySlot.isyaTeacher) }

    var subuhSubject by remember { mutableStateOf(daySlot.subuhSubject) }
    var subuhTeacher by remember { mutableStateOf(daySlot.subuhTeacher) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "Edit Jadwal $className • Hari ${daySlot.dayName}",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Perubahan akan langsung tersimpan untuk jadwal masa mendatang",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. Ba'da Ashar
                item {
                    Text("1. Sesi Ba'da Ashar", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, color = EmeraldPrimary)
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = asharSubject,
                        onValueChange = { asharSubject = it },
                        label = { Text("Mata Pelajaran Ba'da Ashar") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = asharKitab,
                        onValueChange = { asharKitab = it },
                        label = { Text("Nama Kitab Ba'da Ashar") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (availableKitabs.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(availableKitabs) { ktb ->
                                AssistChip(
                                    onClick = {
                                        asharKitab = ktb.title
                                        if (asharSubject.isBlank()) asharSubject = ktb.category
                                    },
                                    label = { Text(ktb.title, fontSize = 10.sp) }
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = asharTeacher,
                        onValueChange = { asharTeacher = it },
                        label = { Text("Guru / Pengampu Ba'da Ashar") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (availableTeachers.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(availableTeachers) { tch ->
                                AssistChip(
                                    onClick = { asharTeacher = tch.name },
                                    label = { Text(tch.name, fontSize = 10.sp) }
                                )
                            }
                        }
                    }
                }

                // 2. Ba'da Maghrib
                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text("2. Sesi Ba'da Maghrib", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, color = EmeraldPrimary)
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = maghribSubject,
                        onValueChange = { maghribSubject = it },
                        label = { Text("Kegiatan / Mapel Ba'da Maghrib") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = maghribTeacher,
                        onValueChange = { maghribTeacher = it },
                        label = { Text("Guru / Pembimbing Ba'da Maghrib (Opsional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // 3. Ba'da Isya'
                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text("3. Sesi Ba'da Isya'", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, color = DanaBlue)
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = isyaSubject,
                        onValueChange = { isyaSubject = it },
                        label = { Text("Mata Pelajaran / Kegiatan Ba'da Isya'") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = isyaKitab,
                        onValueChange = { isyaKitab = it },
                        label = { Text("Nama Kitab Ba'da Isya' (Opsional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (availableKitabs.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(availableKitabs) { ktb ->
                                AssistChip(
                                    onClick = { isyaKitab = ktb.title },
                                    label = { Text(ktb.title, fontSize = 10.sp) }
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = isyaTeacher,
                        onValueChange = { isyaTeacher = it },
                        label = { Text("Guru / Pengampu Ba'da Isya' (Opsional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (availableTeachers.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(availableTeachers) { tch ->
                                AssistChip(
                                    onClick = { isyaTeacher = tch.name },
                                    label = { Text(tch.name, fontSize = 10.sp) }
                                )
                            }
                        }
                    }
                }

                // 4. Ba'da Subuh
                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text("4. Sesi Ba'da Subuh", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, color = Color(0xFFB45309))
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = subuhSubject,
                        onValueChange = { subuhSubject = it },
                        label = { Text("Kitab / Kegiatan Ba'da Subuh") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = subuhTeacher,
                        onValueChange = { subuhTeacher = it },
                        label = { Text("Guru / Pengampu Ba'da Subuh (Opsional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveSlot(
                        daySlot.copy(
                            asharSubject = asharSubject.trim(),
                            asharKitab = asharKitab.trim(),
                            asharTeacher = asharTeacher.trim(),
                            maghribSubject = maghribSubject.trim(),
                            maghribTeacher = maghribTeacher.trim(),
                            isyaSubject = isyaSubject.trim(),
                            isyaKitab = isyaKitab.trim(),
                            isyaTeacher = isyaTeacher.trim(),
                            subuhSubject = subuhSubject.trim(),
                            subuhTeacher = subuhTeacher.trim()
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
            ) {
                Text("Simpan Jadwal")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

// DIALOG: ADD/EDIT TEACHER
@Composable
fun AddEditTeacherDialog(
    teacher: MasterTeacher?,
    onDismiss: () -> Unit,
    onSave: (MasterTeacher) -> Unit
) {
    var nip by remember { mutableStateOf(teacher?.nip ?: "") }
    var name by remember { mutableStateOf(teacher?.name ?: "") }
    var phone by remember { mutableStateOf(teacher?.phone ?: "0812-") }
    var specialization by remember { mutableStateOf(teacher?.specialization ?: "Fiqih") }
    var assignedClass by remember { mutableStateOf(teacher?.assignedClass ?: "Kelas 1") }
    var status by remember { mutableStateOf(teacher?.status ?: "Aktif") }
    var notes by remember { mutableStateOf(teacher?.notes ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (teacher == null) "Tambah Guru Madin Baru" else "Edit Data Guru Madin") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Guru / Ustaz (mis: Bpk. Wisnu)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = nip,
                    onValueChange = { nip = it },
                    label = { Text("Kode Guru / NIP") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Nomor HP / WhatsApp") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = specialization,
                    onValueChange = { specialization = it },
                    label = { Text("Bidang Mapel (mis: Akhlaq, Hadits, Nahwu)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = assignedClass,
                    onValueChange = { assignedClass = it },
                    label = { Text("Kelas Ampuan (mis: Kelas 1 & Kelas 2)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Keterangan Kitab & Jadwal") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        val newTeacher = MasterTeacher(
                            id = teacher?.id ?: "tch_${System.currentTimeMillis().toString().takeLast(6)}",
                            nip = nip.ifBlank { "MDN-2026" },
                            name = name.trim(),
                            phone = phone.trim(),
                            specialization = specialization.trim(),
                            assignedClass = assignedClass.trim(),
                            status = status,
                            notes = notes.trim()
                        )
                        onSave(newTeacher)
                    }
                },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

// DIALOG: ADD/EDIT KITAB
@Composable
fun AddEditKitabDialog(
    kitab: MasterKitab?,
    onDismiss: () -> Unit,
    onSave: (MasterKitab) -> Unit
) {
    var title by remember { mutableStateOf(kitab?.title ?: "") }
    var author by remember { mutableStateOf(kitab?.author ?: "") }
    var category by remember { mutableStateOf(kitab?.category ?: "Fiqih") }
    var targetClass by remember { mutableStateOf(kitab?.targetClass ?: "Kelas 1") }
    var description by remember { mutableStateOf(kitab?.description ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (kitab == null) "Tambah Kitab Diniyah" else "Edit Data Kitab") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Judul Kitab") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = author,
                    onValueChange = { author = it },
                    label = { Text("Pengarang / Mu'allif") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Mata Pelajaran (Fiqih, Akhlaq, Tauhid, Nahwu, Shorof, Tarikh, Hadits, Tajwid, Lughot)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = targetClass,
                    onValueChange = { targetClass = it },
                    label = { Text("Target Kelas (Kelas 1, Kelas 2, Kelas 3, Kelas 4)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Jadwal & Guru Pengampu") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank()) {
                        val newKitab = MasterKitab(
                            id = kitab?.id ?: "ktb_${System.currentTimeMillis().toString().takeLast(6)}",
                            title = title.trim(),
                            author = author.trim(),
                            category = category.trim(),
                            targetClass = targetClass.trim(),
                            description = description.trim()
                        )
                        onSave(newKitab)
                    }
                },
                enabled = title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

// DIALOG: EDIT FULL MADIN CLASS & ALL 7 DAYS SCHEDULE
@Composable
fun EditMadinClassConfigDialog(
    config: MadinClassConfig,
    availableTeachers: List<MasterTeacher>,
    availableKitabs: List<MasterKitab>,
    onDismiss: () -> Unit,
    onSave: (MadinClassConfig) -> Unit
) {
    var className by remember { mutableStateOf(config.className) }
    var academicYear by remember { mutableStateOf(config.academicYear) }
    var room by remember { mutableStateOf(config.room) }
    var waliKelasName by remember { mutableStateOf(config.waliKelasName) }
    var totalStudentsText by remember { mutableStateOf(config.totalStudents.toString()) }

    val weeklySlots = remember(config) {
        mutableStateListOf<MadinWeeklyDaySlot>().apply {
            addAll(config.weeklySchedule)
        }
    }
    var selectedDayIndex by remember { mutableStateOf(0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Pengaturan Jadwal ${config.className}", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                Text("Ubah detail kelas & jadwal mingguan (Senin - Ahad)", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Text("Informasi Kelas & Tahun Ajaran", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = EmeraldPrimary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = className,
                            onValueChange = { className = it },
                            label = { Text("Nama Kelas") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = academicYear,
                            onValueChange = { academicYear = it },
                            label = { Text("Tahun Ajaran") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = room,
                        onValueChange = { room = it },
                        label = { Text("Ruang Kelas") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = waliKelasName,
                            onValueChange = { waliKelasName = it },
                            label = { Text("Wali Kelas") },
                            singleLine = true,
                            modifier = Modifier.weight(1.4f)
                        )
                        OutlinedTextField(
                            value = totalStudentsText,
                            onValueChange = { totalStudentsText = it.filter { c -> c.isDigit() } },
                            label = { Text("Jml Santri") },
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                    }
                }

                if (weeklySlots.isNotEmpty()) {
                    item {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Text("Pilih Hari untuk Diedit:", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = EmeraldPrimary)
                        Spacer(modifier = Modifier.height(4.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(weeklySlots.size) { idx ->
                                val slot = weeklySlots[idx]
                                FilterChip(
                                    selected = selectedDayIndex == idx,
                                    onClick = { selectedDayIndex = idx },
                                    label = { Text(slot.dayName, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = EmeraldPrimary,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                    }

                    val activeSlot = weeklySlots.getOrNull(selectedDayIndex)
                    if (activeSlot != null) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Jadwal Hari ${activeSlot.dayName}",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 12.sp,
                                        color = EmeraldPrimary
                                    )

                                    OutlinedTextField(
                                        value = activeSlot.asharSubject,
                                        onValueChange = { v -> weeklySlots[selectedDayIndex] = activeSlot.copy(asharSubject = v) },
                                        label = { Text("Ba'da Ashar - Mapel") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = activeSlot.asharKitab,
                                        onValueChange = { v -> weeklySlots[selectedDayIndex] = activeSlot.copy(asharKitab = v) },
                                        label = { Text("Ba'da Ashar - Kitab") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = activeSlot.asharTeacher,
                                        onValueChange = { v -> weeklySlots[selectedDayIndex] = activeSlot.copy(asharTeacher = v) },
                                        label = { Text("Ba'da Ashar - Guru") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    OutlinedTextField(
                                        value = activeSlot.maghribSubject,
                                        onValueChange = { v -> weeklySlots[selectedDayIndex] = activeSlot.copy(maghribSubject = v) },
                                        label = { Text("Ba'da Maghrib - Kegiatan/Mapel") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    OutlinedTextField(
                                        value = activeSlot.isyaSubject,
                                        onValueChange = { v -> weeklySlots[selectedDayIndex] = activeSlot.copy(isyaSubject = v) },
                                        label = { Text("Ba'da Isya' - Mapel/Kegiatan") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = activeSlot.isyaKitab,
                                        onValueChange = { v -> weeklySlots[selectedDayIndex] = activeSlot.copy(isyaKitab = v) },
                                        label = { Text("Ba'da Isya' - Kitab") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = activeSlot.isyaTeacher,
                                        onValueChange = { v -> weeklySlots[selectedDayIndex] = activeSlot.copy(isyaTeacher = v) },
                                        label = { Text("Ba'da Isya' - Guru") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    OutlinedTextField(
                                        value = activeSlot.subuhSubject,
                                        onValueChange = { v -> weeklySlots[selectedDayIndex] = activeSlot.copy(subuhSubject = v) },
                                        label = { Text("Ba'da Subuh - Kitab/Kegiatan") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = activeSlot.subuhTeacher,
                                        onValueChange = { v -> weeklySlots[selectedDayIndex] = activeSlot.copy(subuhTeacher = v) },
                                        label = { Text("Ba'da Subuh - Guru") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val updatedList = weeklySlots.toList()
                    val updatedAsharSummary = updatedList.take(3).joinToString(" • ") { "${it.asharSubject} (${it.asharKitab})" }
                    val updatedAsharTeachers = updatedList.map { it.asharTeacher }.filter { it.isNotBlank() }.distinct().joinToString(" / ")
                    val updatedIsyaSummary = updatedList.take(3).joinToString(" • ") {
                        if (it.isyaKitab.isNotBlank() && it.isyaKitab != it.isyaSubject) "${it.isyaSubject} (${it.isyaKitab})" else it.isyaSubject
                    }
                    val updatedIsyaTeachers = updatedList.map { it.isyaTeacher }.filter { it.isNotBlank() }.distinct().joinToString(" / ")

                    val updated = config.copy(
                        className = className.trim().ifBlank { config.className },
                        academicYear = academicYear.trim().ifBlank { "2026/2027" },
                        room = room.trim(),
                        waliKelasName = waliKelasName.trim(),
                        totalStudents = totalStudentsText.toIntOrNull() ?: config.totalStudents,
                        session1Kitab = updatedAsharSummary.ifBlank { config.session1Kitab },
                        session1Teacher = updatedAsharTeachers.ifBlank { config.session1Teacher },
                        session3Kitab = updatedIsyaSummary.ifBlank { config.session3Kitab },
                        session3Teacher = updatedIsyaTeachers.ifBlank { config.session3Teacher },
                        weeklySchedule = updatedList
                    )
                    onSave(updated)
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
            ) {
                Text("Simpan Perubahan")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
