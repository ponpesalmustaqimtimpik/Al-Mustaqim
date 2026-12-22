package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.*
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt

@Composable
internal fun IstimaMurottalDialog(
    student: Student,
    teacherName: String,
    onDismiss: () -> Unit,
    onSave: (HafalanRecord) -> Unit
) {
    var selectedIstimaJuz by remember { mutableIntStateOf(30) }
    var istimaDurationMinutes by remember { mutableIntStateOf(45) }
    var istimaNotes by remember { mutableStateOf("Tuntas menyimak murottal Syaikh Mishary Rashid selama 45 menit penuh dengan khusyuk.") }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, GenZPurple),
            modifier = Modifier
                .fillMaxWidth()
                .padding(6.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Headphones, contentDescription = null, tint = GenZPurple, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("Mode Istima' Murottal (Udzur Syar'i)", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = GenZPurple)
                            Text(student.fullName, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup", modifier = Modifier.size(18.dp))
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = GenZPurple.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = "Standar Kurikulum Putri: Santriwati yang sedang udzur (haidh) wajib memenuhi target mutlak menyimak audio murottal minimal 45 menit/hari sebagai pengganti setoran lisan.",
                        fontSize = 10.5.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                Text("Pilih Juz yang Disimak:", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(30, 29, 1, 2, 3, 4, 5, 18, 22, 27).forEach { jNum ->
                        FilterChip(
                            selected = selectedIstimaJuz == jNum,
                            onClick = { selectedIstimaJuz = jNum },
                            label = { Text("Juz $jNum", fontSize = 11.sp) }
                        )
                    }
                }

                Text("Durasi Simakan Audio (Target Mutlak ≥ 45 Menit):", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(30, 45, 60, 90).forEach { mins ->
                        val isSelected = istimaDurationMinutes == mins
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { istimaDurationMinutes = mins },
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSelected) GenZPurple else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ) {
                            Text(
                                text = "$mins Menit",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = istimaNotes,
                    onValueChange = { istimaNotes = it },
                    label = { Text("Catatan Simakan / Qari'", fontSize = 11.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 2
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Batal")
                    }
                    Button(
                        onClick = {
                            val surahForJuz = SampleSurahs.firstOrNull { it.juz == selectedIstimaJuz } ?: SampleSurahs.first()
                            val nowStr = SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", Locale.getDefault()).format(Date())
                            val isTargetMet = istimaDurationMinutes >= 45
                            onSave(
                                HafalanRecord(
                                    id = "haf_" + UUID.randomUUID().toString().take(8),
                                    studentId = student.id,
                                    studentName = student.fullName,
                                    surahName = "${surahForJuz.name} (Istima' $istimaDurationMinutes Menit)",
                                    surahNumber = surahForJuz.number,
                                    ayatStart = 1,
                                    ayatEnd = surahForJuz.totalAyat,
                                    juzNumber = selectedIstimaJuz,
                                    setoranType = "Istima' ($istimaDurationMinutes Menit)",
                                    kelancaran = if (isTargetMet) "Mumtaz (Target 45m Terpenuhi)" else "Maqbul (< 45m)",
                                    tajwidScore = "A",
                                    makhrajScore = "A",
                                    adabScore = "A+",
                                    status = if (isTargetMet) HafalanStatus.APPROVED else HafalanStatus.NEEDS_REVISION,
                                    teacherName = teacherName,
                                    notes = istimaNotes,
                                    timestamp = nowStr,
                                    pageCount = 0.75,
                                    mistakeCount = 0,
                                    weightedScore = if (isTargetMet) 95 else 70
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GenZPurple),
                        modifier = Modifier.weight(1.3f)
                    ) {
                        Text("Simpan Istima'", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun MutabaahDetailDialog(
    student: Student,
    completedDaysCount: Int,
    isAchieved: Boolean,
    onToggleAchieved: () -> Unit,
    onDismiss: () -> Unit
) {
    val isPutra = student.gender == Gender.PUTRA

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Buku Mutaba'ah Mingguan",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup", modifier = Modifier.size(18.dp))
                    }
                }

                HorizontalDivider()

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (isPutra) EmeraldContainer else GenZPurple.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = if (isPutra) EmeraldPrimary else GenZPurple,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(text = student.fullName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            text = "Kelas ${student.className} • ${student.roomName}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Halaqah: ${student.halaqahGroup}",
                            fontSize = 11.sp,
                            color = EmeraldPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(text = "Target Kurikulum & Mingguan Santri:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text(
                            text = if (isPutra) "• Target Pace Putra: 0.5 Kaca/Hari (3.5 Kaca/Pekan)"
                            else "• Target Pace Putri: 0.75 Kaca/Hari (5.25 Kaca/Pekan)",
                            fontSize = 11.sp
                        )
                        Text(text = "• Muraja'ah: Minimal 1 Juz per pekan (Ba'da Maghrib)", fontSize = 11.sp)
                        Text(text = "• Amalan Yaumiyah: Qiyamul Lail, Dhuha & Tilawah Mandiri", fontSize = 11.sp)
                        Text(
                            text = "Status Pekan Ini: ${if (isAchieved) "Target Tercapai ($completedDaysCount/7 Hari)" else "Dalam Progres ($completedDaysCount/7 Hari)"}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isAchieved) StatusSuccess else StatusWarning
                        )
                    }
                }

                Button(
                    onClick = onToggleAchieved,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isAchieved) StatusWarning else EmeraldPrimary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isAchieved) "Tandai Belum Selesai" else "Tandai Target Tercapai Penuh",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
internal fun AddHafalanDialog(
    students: List<Student>,
    teacherName: String,
    initialStudent: Student? = null,
    initialJuz: Int? = null,
    initialSetoranType: String? = null,
    initialSurahNumber: Int? = null,
    initialAyatStart: Int? = null,
    onDismiss: () -> Unit,
    onSave: (HafalanRecord) -> Unit
) {
    val fallbackStudent = Student("0", "0", "0", "Santri", "Santri", Gender.PUTRA, "", "", "", "", "", "", "", "", "", "")
    var selectedStudent by remember { mutableStateOf(initialStudent ?: students.firstOrNull() ?: fallbackStudent) }
    var studentSearchQuery by remember { mutableStateOf("") }

    var setoranType by remember { mutableStateOf(initialSetoranType ?: "Ziyadah (Baru)") }
    var selectedJuzFilter by remember { mutableIntStateOf(initialJuz ?: 0) }
    var surahSearchQuery by remember { mutableStateOf("") }

    val initialSurahObj = remember(initialSurahNumber, initialJuz) {
        SampleSurahs.find { it.number == initialSurahNumber }
            ?: SampleSurahs.find { it.juz == initialJuz }
            ?: SampleSurahs.find { it.number == 78 }
            ?: SampleSurahs.first()
    }
    var selectedSurah by remember { mutableStateOf(initialSurahObj) }
    var ayatStart by remember { mutableStateOf((initialAyatStart ?: 1).coerceAtMost(selectedSurah.totalAyat).toString()) }
    var ayatEnd by remember { mutableStateOf(selectedSurah.totalAyat.toString()) }
    var pageCount by remember {
        mutableDoubleStateOf(if (selectedStudent.gender == Gender.PUTRI) 0.75 else 0.5)
    }

    val gradeToNumeric = mapOf("A+" to 97, "A" to 90, "B+" to 83, "B" to 76, "C" to 64)
    var kelancaranGrade by remember { mutableStateOf("A") }
    var makhrajGrade by remember { mutableStateOf("A") }
    var tajwidGrade by remember { mutableStateOf("A") }
    var adabGrade by remember { mutableStateOf("A+") }
    var mistakeCount by remember { mutableIntStateOf(0) }

    val calculatedWeightedScore = remember(kelancaranGrade, makhrajGrade, tajwidGrade, mistakeCount) {
        val kScore = ((gradeToNumeric[kelancaranGrade] ?: 90) - (mistakeCount * 3)).coerceIn(50, 100)
        val mScore = gradeToNumeric[makhrajGrade] ?: 90
        val tScore = gradeToNumeric[tajwidGrade] ?: 90
        ((kScore * 0.40) + (mScore * 0.30) + (tScore * 0.30)).roundToInt().coerceIn(50, 100)
    }

    val calculatedPredicate = remember(calculatedWeightedScore) {
        when {
            calculatedWeightedScore >= 90 -> "Mumtaz (Sempurna)"
            calculatedWeightedScore >= 82 -> "Jayyid Jiddan (Sangat Baik)"
            calculatedWeightedScore >= 75 -> "Jayyid (Baik)"
            else -> "Maqbul (Perlu Muraja'ah)"
        }
    }

    var notes by remember { mutableStateOf("Alhamdulillah bacaan tartil, makharijul huruf & hukum tajwid tepat.") }

    val filteredStudents = remember(students, studentSearchQuery) {
        if (studentSearchQuery.isBlank()) students
        else students.filter {
            it.fullName.contains(studentSearchQuery, ignoreCase = true) ||
                it.className.contains(studentSearchQuery, ignoreCase = true) ||
                it.halaqahGroup.contains(studentSearchQuery, ignoreCase = true)
        }
    }

    val filteredSurahs = remember(selectedJuzFilter, surahSearchQuery) {
        SampleSurahs.filter { surah ->
            val matchesJuz = selectedJuzFilter == 0 || surah.juz == selectedJuzFilter
            val matchesSearch = surahSearchQuery.isBlank() ||
                surah.name.contains(surahSearchQuery, ignoreCase = true) ||
                surah.number.toString() == surahSearchQuery.trim()
            matchesJuz && matchesSearch
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .padding(2.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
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
                            text = "Formulir Setoran & Rubrik Tahfidz",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = EmeraldPrimary
                        )
                        Text(
                            text = "Penyimak: $teacherName • 114 Surah Al-Qur'an",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup")
                    }
                }

                HorizontalDivider()

                Text("1. Pilih Santri (${students.size} Santri Terdaftar):", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = studentSearchQuery,
                    onValueChange = { studentSearchQuery = it },
                    placeholder = { Text("Cari nama santri / kelas / halaqah...", fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    filteredStudents.forEach { st ->
                        val isSelected = selectedStudent.id == st.id
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, if (isSelected) GoldAccent else Color.Transparent),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    selectedStudent = st
                                    pageCount = if (st.gender == Gender.PUTRI) 0.75 else 0.5
                                }
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(
                                    text = st.fullName,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${st.className} • ${st.currentJuz} Juz",
                                    fontSize = 9.5.sp,
                                    color = if (isSelected) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Text("2. Jenis Setoran:", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "Ziyadah (Baru)",
                        "Muraja'ah",
                        "Tasmi' 1 Juz",
                        "Munaqasyah (Ujian)",
                        "Tahsin / Bin-Nazhar"
                    ).forEach { typeOpt ->
                        val isSelected = setoranType == typeOpt
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                setoranType = typeOpt
                                if (typeOpt.contains("Tasmi", ignoreCase = true)) {
                                    pageCount = 20.0
                                }
                            },
                            label = { Text(typeOpt, fontSize = 11.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldPrimary,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }

                Text("3. Pilih Juz & Surah Al-Qur'an (114 Surah):", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    val juzList = listOf(0, 30, 29, 1, 2, 3, 4, 5) + (6..28).toList()
                    juzList.forEach { juzOpt ->
                        val isSelected = selectedJuzFilter == juzOpt
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSelected) GoldAccent.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            border = BorderStroke(1.dp, if (isSelected) GoldAccent else Color.Transparent),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selectedJuzFilter = juzOpt }
                        ) {
                            Text(
                                text = if (juzOpt == 0) "Semua Juz" else "Juz $juzOpt",
                                fontSize = 10.sp,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (isSelected) GoldAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = surahSearchQuery,
                    onValueChange = { surahSearchQuery = it },
                    placeholder = { Text("Cari nama atau nomor surah (1 - 114)...", fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    filteredSurahs.forEach { surah ->
                        val isSelected = selectedSurah.number == surah.number
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    selectedSurah = surah
                                    ayatStart = "1"
                                    ayatEnd = surah.totalAyat.toString()
                                }
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(
                                    text = "${surah.number}. ${surah.name}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Juz ${surah.juz} • ${surah.totalAyat} Ayat",
                                    fontSize = 9.sp,
                                    color = if (isSelected) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = ayatStart,
                        onValueChange = { ayatStart = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Ayat Mulai", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = ayatEnd,
                        onValueChange = { ayatEnd = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Ayat Akhir (Maks ${selectedSurah.totalAyat})", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }

                Text("Jumlah Capaian Kaca / Halaman Mushaf:", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0.5, 0.75, 1.0, 2.0, 5.0, 10.0, 20.0).forEach { kacaOpt ->
                        val isSelected = pageCount == kacaOpt
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSelected) CyberOrangePrimary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { pageCount = kacaOpt }
                        ) {
                            Text(
                                text = if (kacaOpt == 20.0) "20 Kaca (1 Juz)" else "$kacaOpt Kaca",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "4. Rubrik Penilaian Tahfidz",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = GoldAccent
                            )
                            Text(
                                text = "Skor: $calculatedWeightedScore/100 • ${calculatedPredicate.substringBefore(" ")}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (calculatedWeightedScore >= 75) EmeraldPrimary else StatusError
                            )
                        }

                        RubricGradeSelectorRow(
                            title = "Kelancaran (40%)",
                            selectedGrade = kelancaranGrade,
                            onSelectGrade = { kelancaranGrade = it }
                        )
                        RubricGradeSelectorRow(
                            title = "Makharijul Huruf (30%)",
                            selectedGrade = makhrajGrade,
                            onSelectGrade = { makhrajGrade = it }
                        )
                        RubricGradeSelectorRow(
                            title = "Tajwid & Ahkam (30%)",
                            selectedGrade = tajwidGrade,
                            onSelectGrade = { tajwidGrade = it }
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Jumlah Koreksi / Tanbih Ayat:", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { if (mistakeCount > 0) mistakeCount-- },
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Text("-", fontWeight = FontWeight.ExtraBold)
                                }
                                Text("$mistakeCount x", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                                OutlinedButton(
                                    onClick = { mistakeCount++ },
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Text("+", fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    }
                }

                Text("5. Catatan & Evaluasi Ustaz Penyimak:", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "Bacaan tartil, makhraj & tajwid tepat.",
                        "Lancar (Mutqin), lanjutkan ke kaca berikutnya.",
                        "Perhatikan panjang pendek Mad & Ghunnah.",
                        "Perlu diulang 3x sebelum tambah ayat baru."
                    ).forEach { tpl ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { notes = tpl }
                        ) {
                            Text(
                                text = tpl,
                                fontSize = 9.5.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Catatan / Koreksi Tajwid", fontSize = 11.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = false,
                    maxLines = 2
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Batal")
                    }
                    Button(
                        onClick = {
                            val nowStr = SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", Locale.getDefault()).format(Date())
                            val startInt = (ayatStart.toIntOrNull() ?: 1).coerceIn(1, selectedSurah.totalAyat)
                            val endInt = (ayatEnd.toIntOrNull() ?: selectedSurah.totalAyat).coerceIn(startInt, selectedSurah.totalAyat)
                            val autoStatus = if (calculatedWeightedScore >= 75) HafalanStatus.APPROVED else HafalanStatus.NEEDS_REVISION
                            onSave(
                                HafalanRecord(
                                    id = "haf_" + UUID.randomUUID().toString().take(8),
                                    studentId = selectedStudent.id,
                                    studentName = selectedStudent.fullName,
                                    surahName = selectedSurah.name,
                                    surahNumber = selectedSurah.number,
                                    ayatStart = startInt,
                                    ayatEnd = endInt,
                                    juzNumber = selectedSurah.juz,
                                    setoranType = setoranType,
                                    kelancaran = calculatedPredicate,
                                    tajwidScore = tajwidGrade,
                                    makhrajScore = makhrajGrade,
                                    adabScore = adabGrade,
                                    status = autoStatus,
                                    teacherName = teacherName,
                                    notes = notes,
                                    timestamp = nowStr,
                                    pageCount = pageCount,
                                    mistakeCount = mistakeCount,
                                    weightedScore = calculatedWeightedScore
                                )
                            )
                        },
                        modifier = Modifier.weight(1.3f),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Simpan Setoran", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun RubricGradeSelectorRow(
    title: String,
    selectedGrade: String,
    onSelectGrade: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = title, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("A+", "A", "B+", "B", "C").forEach { grade ->
                val isSelected = selectedGrade == grade
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onSelectGrade(grade) }
                ) {
                    Text(
                        text = grade,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun StudentSelectDialogForTahfidzReport(
    students: List<Student>,
    hafalanRecords: List<HafalanRecord>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedStudent by remember { mutableStateOf(students.firstOrNull()) }
    var searchQuery by remember { mutableStateOf("") }

    val filteredStudents = remember(students, searchQuery) {
        if (searchQuery.isBlank()) students
        else students.filter { it.fullName.contains(searchQuery, ignoreCase = true) || it.className.contains(searchQuery, ignoreCase = true) }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .padding(6.dp)
                .testTag("cetak_raport_tahfidz_dialog"),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.PictureAsPdf,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Cetak Raport Tahfidz 30 Juz",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = EmeraldPrimary
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup")
                    }
                }

                Text(
                    text = "Pilih santri untuk menerbitkan Raport Mutaba'ah Tahfidz resmi.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Cari nama santri / kelas...", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                )

                Spacer(modifier = Modifier.height(10.dp))

                LazyColumn(
                    modifier = Modifier.heightIn(max = 220.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filteredStudents, key = { it.id }) { st ->
                        val isSelected = selectedStudent?.id == st.id
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) EmeraldContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) EmeraldPrimary else Color.Transparent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedStudent = st }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(st.fullName, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Text("${st.className} • Capaian: ${st.currentJuz} / 30 Juz", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (isSelected) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(0.8f)
                    ) {
                        Text("Batal")
                    }

                    Button(
                        onClick = {
                            selectedStudent?.let { st ->
                                val pdf = com.example.util.PdfReportGenerator.generateTahfidzReportPdf(
                                    context = context,
                                    student = st,
                                    hafalanList = hafalanRecords
                                )
                                if (pdf != null) {
                                    Toast.makeText(context, "📄 Raport Tahfidz 30 Juz Berhasil Dibuat: ${pdf.name}", Toast.LENGTH_LONG).show()
                                    com.example.util.PdfReportGenerator.openPdfFile(context, pdf, "Buka / Cetak Raport Tahfidz PDF")
                                } else {
                                    Toast.makeText(context, "Gagal Membuat Raport Tahfidz PDF", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        enabled = selectedStudent != null,
                        modifier = Modifier.weight(1.2f),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Cetak PDF", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            selectedStudent?.let { st ->
                                val pdf = com.example.util.PdfReportGenerator.generateTahfidzReportPdf(
                                    context = context,
                                    student = st,
                                    hafalanList = hafalanRecords
                                )
                                com.example.util.PdfReportGenerator.shareTahfidzReportViaWhatsApp(context, st, pdf)
                            }
                        },
                        enabled = selectedStudent != null,
                        modifier = Modifier.weight(1.1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9))
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.White)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Kirim WA", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
    }
}
