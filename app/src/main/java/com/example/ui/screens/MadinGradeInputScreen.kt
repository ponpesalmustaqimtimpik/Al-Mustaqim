package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.*
import com.example.ui.components.ImtihanRaporPdfActionDialog
import com.example.ui.theme.*
import com.example.util.PdfReportGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MadinGradeInputScreen(
    currentUser: UserProfile,
    students: List<Student>,
    masterKitabs: List<MasterKitab>,
    madinClassConfigs: List<MadinClassConfig>,
    madinScores: List<MadinScoreRecord>,
    hafalanRecords: List<HafalanRecord> = emptyList(),
    attendanceRecords: List<AttendanceRecord> = emptyList(),
    madinAttendanceRecords: List<MadinAttendanceRecord> = emptyList(),
    disciplineViolations: List<DisciplineViolationItem> = emptyList(),
    institution: InstitutionSettings = InstitutionSettings(),
    onSaveScore: (MadinScoreRecord) -> Unit,
    onBatchSaveScores: (List<MadinScoreRecord>) -> Unit,
    onNavigateBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val canCreateRapor = currentUser.role.canCreateAndManageRapor
    var isExportingClassPdf by remember { mutableStateOf(false) }
    var selectedImtihanStudent by remember { mutableStateOf<Student?>(null) }
    var selectedClassId by remember { mutableStateOf(madinClassConfigs.firstOrNull()?.id ?: "cls_01") }
    val currentClassConfig = madinClassConfigs.find { it.id == selectedClassId } ?: madinClassConfigs.firstOrNull()

    // Filter kitabs for current class
    val availableKitabs = remember(selectedClassId, masterKitabs, currentClassConfig) {
        val classLabel = currentClassConfig?.className ?: "Kelas 1 Ula A"
        val filtered = masterKitabs.filter {
            it.targetClass.equals(classLabel, ignoreCase = true) ||
            it.targetClass.equals("Semua Kelas", ignoreCase = true)
        }
        if (filtered.isNotEmpty()) filtered else masterKitabs.take(4)
    }

    var selectedKitabId by remember { mutableStateOf(availableKitabs.firstOrNull()?.id ?: "ktb_001") }
    LaunchedEffect(availableKitabs) {
        if (availableKitabs.none { it.id == selectedKitabId }) {
            selectedKitabId = availableKitabs.firstOrNull()?.id ?: ""
        }
    }
    val currentKitab = availableKitabs.find { it.id == selectedKitabId } ?: availableKitabs.firstOrNull()

    // Students in this class
    var searchQuery by remember { mutableStateOf("") }
    val classStudents = remember(students, currentClassConfig, selectedClassId, searchQuery) {
        val cName = currentClassConfig?.className?.trim() ?: ""
        students.filter { st ->
            val stClass = st.className.trim()
            val matchesClass = cName.isEmpty() ||
                stClass.equals(cName, ignoreCase = true) ||
                stClass.startsWith(cName, ignoreCase = true) ||
                cName.startsWith(stClass, ignoreCase = true) ||
                st.classId == selectedClassId
            matchesClass &&
                (searchQuery.isBlank() || st.fullName.contains(searchQuery, ignoreCase = true) || st.nis.contains(searchQuery))
        }
    }

    // Local mutable state for editing scores
    var editingStudent by remember { mutableStateOf<Student?>(null) }
    var inputDailyScore by remember { mutableStateOf("85") }
    var inputExamScore by remember { mutableStateOf("88") }
    var inputNotes by remember { mutableStateOf("") }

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
                // Compact Inline Header (tanpa duplikasi TopAppBar)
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
                            modifier = Modifier.testTag("madin_grade_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali", tint = Color.White)
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White)
                                .border(1.dp, GoldAccent.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                                .padding(3.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.logo_imtihan),
                                contentDescription = "Logo Imtihan Almustaqim",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Evaluasi Madrasah Diniyah",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = if (canCreateRapor) "Input Nilai & Rapor Imtihan PDF" else "Input Nilai Madrasah Diniyah",
                                fontSize = 11.sp,
                                color = TextBlueGrey
                            )
                        }
                        if (canCreateRapor) {
                            FilledTonalButton(
                                onClick = {
                                    if (isExportingClassPdf || classStudents.isEmpty()) return@FilledTonalButton
                                    isExportingClassPdf = true
                                    val classLabel = currentClassConfig?.className ?: "Kelas Madin"
                                    coroutineScope.launch {
                                        val pdfFile = withContext(Dispatchers.IO) {
                                            PdfReportGenerator.generateClassImtihanReportsPdf(
                                                context = context,
                                                className = classLabel,
                                                classStudents = classStudents,
                                                allMadinScores = madinScores,
                                                masterKitabs = masterKitabs,
                                                madinClassConfigs = madinClassConfigs,
                                                attendanceRecords = attendanceRecords,
                                                madinAttendanceRecords = madinAttendanceRecords,
                                                disciplineViolations = disciplineViolations,
                                                institution = institution
                                            )
                                        }
                                        isExportingClassPdf = false
                                        if (pdfFile != null && pdfFile.exists()) {
                                            PdfReportGenerator.openPdfFile(context, pdfFile, "Rapor Imtihan $classLabel")
                                            Toast.makeText(
                                                context,
                                                "Rapor Imtihan 1 Kelas ($classLabel) berhasil dibuat",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        } else {
                                            Toast.makeText(context, "Gagal membuat Rapor Imtihan Kelas PDF", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                enabled = !isExportingClassPdf && classStudents.isNotEmpty(),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = EmeraldPrimary.copy(alpha = 0.22f),
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("madin_export_class_imtihan_pdf")
                            ) {
                                Icon(
                                    Icons.Default.PictureAsPdf,
                                    contentDescription = "Unduh Rapor Imtihan Satu Kelas",
                                    modifier = Modifier.size(16.dp),
                                    tint = EmeraldPrimary
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isExportingClassPdf) "Proses..." else "Rapor Kelas",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                // 1. Selector Kelas Madin
                Text(
                    text = "PILIH KELAS DINIYAH",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = GoldAccent,
                    letterSpacing = 0.8.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(madinClassConfigs) { cfg ->
                        val isSelected = cfg.id == selectedClassId
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) EmeraldPrimary else SlateCardSurface,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (isSelected) EmeraldPrimary else BorderDark
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedClassId = cfg.id }
                                .testTag("select_class_${cfg.id}")
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(
                                    text = cfg.className,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) Color.White else TextWhitePrimary
                                )
                                Text(
                                    text = "Wali: ${cfg.waliKelasName.substringBefore(",")}",
                                    fontSize = 10.sp,
                                    color = if (isSelected) Color.White.copy(alpha = 0.85f) else TextBlueGrey
                                )
                            }
                        }
                    }
                }
            }

            item {
                // 2. Selector Kitab Kuning
                Text(
                    text = "PILIH KITAB",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = GoldAccent,
                    letterSpacing = 0.8.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(availableKitabs) { ktb ->
                        val isSelected = ktb.id == selectedKitabId
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) CyberOrangePrimary.copy(alpha = 0.2f) else SlateCardSurface,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (isSelected) CyberOrangePrimary else BorderDark
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedKitabId = ktb.id }
                                .testTag("select_kitab_${ktb.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                    contentDescription = null,
                                    tint = if (isSelected) CyberOrangePrimary else TextBlueGrey,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = ktb.title,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) CyberOrangePrimary else TextWhitePrimary
                                    )
                                    Text(
                                        text = "${ktb.category} • ${ktb.author.take(16)}",
                                        fontSize = 9.5.sp,
                                        color = TextBlueGrey
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Pencarian & Statistik Kelas
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SlateCardSurface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, BorderDark),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Daftar Santri (${classStudents.size} Anak)",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextWhitePrimary
                            )
                            Text(
                                text = "Bobot: Harian 40% | Imtihan 60%",
                                fontSize = 10.sp,
                                color = GoldAccent,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Cari santri", fontSize = 11.sp, color = TextBlueGrey) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextBlueGrey, modifier = Modifier.size(16.dp)) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = EmeraldPrimary,
                                unfocusedBorderColor = BorderDark,
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("madin_grade_search_input")
                        )
                    }
                }
            }

            // 4. Daftar Santri & Input Nilai
            if (classStudents.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Tidak ditemukan di kelas ini.",
                            fontSize = 12.sp,
                            color = TextBlueGrey
                        )
                    }
                }
            } else {
                items(classStudents) { student ->
                    val existingScore = madinScores.find {
                        it.studentId == student.id && it.kitabId == (currentKitab?.id ?: "")
                    }
                    val daily = existingScore?.dailyScore ?: 85
                    val exam = existingScore?.examScore ?: 88
                    val finalVal = (daily * 0.40f + exam * 0.60f).roundToInt()
                    val predikat = when {
                        finalVal >= 90 -> "Mumtaz (A)"
                        finalVal >= 80 -> "Jayyid Jiddan (B+)"
                        finalVal >= 70 -> "Jayyid (B)"
                        finalVal >= 60 -> "Maqbul (C)"
                        else -> "Rasib (D)"
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SlateCardSurface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, BorderDark),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(EmeraldPrimary.copy(alpha = 0.2f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = student.fullName.take(1),
                                            fontWeight = FontWeight.Bold,
                                            color = EmeraldPrimary,
                                            fontSize = 14.sp
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = student.fullName,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextWhitePrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "NIS: ${student.nis} • Kamar: ${student.roomName}",
                                            fontSize = 10.sp,
                                            color = TextBlueGrey
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (finalVal >= 80) EmeraldPrimary.copy(alpha = 0.15f) else GoldAccent.copy(alpha = 0.15f),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, if (finalVal >= 80) EmeraldPrimary else GoldAccent)
                                ) {
                                    Text(
                                        text = "$finalVal • $predikat",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (finalVal >= 80) EmeraldPrimary else GoldAccent,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Nilai breakdown & action buttons
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Column {
                                        Text("Harian (40%)", fontSize = 9.5.sp, color = TextBlueGrey)
                                        Text("$daily", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextWhitePrimary)
                                    }
                                    Column {
                                        Text("Imtihan (60%)", fontSize = 9.5.sp, color = TextBlueGrey)
                                        Text("$exam", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextWhitePrimary)
                                    }
                                    Column {
                                        Text("Nilai Akhir", fontSize = 9.5.sp, color = TextBlueGrey)
                                        Text("$finalVal", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = CyberOrangePrimary)
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    // Tombol Input/Edit Nilai
                                    OutlinedButton(
                                        onClick = {
                                            editingStudent = student
                                            inputDailyScore = "$daily"
                                            inputExamScore = "$exam"
                                            inputNotes = existingScore?.notes ?: "Pemahaman materi kitab sangat baik."
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CyberOrangePrimary),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, CyberOrangePrimary),
                                        modifier = Modifier.testTag("edit_grade_${student.id}")
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(12.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Input Nilai", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }

                                    if (canCreateRapor) {
                                        // Tombol Rapor Imtihan Santri (khusus Admin)
                                        Button(
                                            onClick = {
                                                selectedImtihanStudent = student
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("print_erapor_${student.id}")
                                        ) {
                                            Icon(Icons.Default.PictureAsPdf, contentDescription = "Rapor Imtihan PDF", modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Rapor Imtihan", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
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

    // Dialog Input Nilai Santri
    if (editingStudent != null) {
        val targetStudent = editingStudent!!
        AlertDialog(
            onDismissRequest = { editingStudent = null },
            title = {
                Column {
                    Text(
                        text = "Input Nilai Diniyah Santri",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "${targetStudent.fullName} • ${currentKitab?.title ?: "Kitab"}",
                        fontSize = 11.sp,
                        color = GoldAccent
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Mata Pelajaran: ${currentKitab?.title} (${currentKitab?.category})\nPengampu: ${currentClassConfig?.session1Teacher ?: "Asatidz Madin"}",
                        fontSize = 11.sp,
                        color = TextBlueGrey
                    )

                    OutlinedTextField(
                        value = inputDailyScore,
                        onValueChange = { inputDailyScore = it.filter { ch -> ch.isDigit() }.take(3) },
                        label = { Text("Nilai Harian (Bobot 40%)", fontSize = 11.sp) },
                        placeholder = { Text("0 - 100") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmeraldPrimary,
                            unfocusedBorderColor = BorderDark,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_daily_score")
                    )

                    OutlinedTextField(
                        value = inputExamScore,
                        onValueChange = { inputExamScore = it.filter { ch -> ch.isDigit() }.take(3) },
                        label = { Text("Nilai Ujian Imtihan Semester (Bobot 60%)", fontSize = 11.sp) },
                        placeholder = { Text("0 - 100") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmeraldPrimary,
                            unfocusedBorderColor = BorderDark,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_exam_score")
                    )

                    val dVal = inputDailyScore.toIntOrNull() ?: 0
                    val eVal = inputExamScore.toIntOrNull() ?: 0
                    val previewFinal = (dVal * 0.40f + eVal * 0.60f).roundToInt()
                    val previewPredikat = when {
                        previewFinal >= 90 -> "Mumtaz (A)"
                        previewFinal >= 80 -> "Jayyid Jiddan (B+)"
                        previewFinal >= 70 -> "Jayyid (B)"
                        previewFinal >= 60 -> "Maqbul (C)"
                        else -> "Rasib (D)"
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = EmeraldPrimary.copy(alpha = 0.15f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Kalkulasi Nilai Akhir:", fontSize = 11.sp, color = TextWhitePrimary)
                            Text("$previewFinal ($previewPredikat)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                        }
                    }

                    OutlinedTextField(
                        value = inputNotes,
                        onValueChange = { inputNotes = it },
                        label = { Text("Evaluasi Pengajar", fontSize = 11.sp) },
                        placeholder = { Text("Keterangan capaian santri...") },
                        maxLines = 2,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmeraldPrimary,
                            unfocusedBorderColor = BorderDark,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_score_notes")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val d = (inputDailyScore.toIntOrNull() ?: 0).coerceIn(0, 100)
                        val e = (inputExamScore.toIntOrNull() ?: 0).coerceIn(0, 100)
                        val record = MadinScoreRecord(
                            id = "mds_${targetStudent.id}_${currentKitab?.id ?: "ktb"}",
                            studentId = targetStudent.id,
                            studentName = targetStudent.fullName,
                            studentNis = targetStudent.nis,
                            classId = selectedClassId,
                            className = currentClassConfig?.className ?: "Kelas 1 Ula A",
                            kitabId = currentKitab?.id ?: "ktb_001",
                            kitabTitle = currentKitab?.title ?: "Kitab Diniyah",
                            kitabCategory = currentKitab?.category ?: "Fiqih",
                            teacherName = currentClassConfig?.session1Teacher ?: "Ust. Ahmad Al-Hafidz, Lc.",
                            dailyScore = d,
                            examScore = e,
                            notes = inputNotes.ifBlank { "Hafalan matan dan pemahaman kaidah baik." },
                            recordedBy = currentUser.name.ifBlank { "Wali Kelas Madin" }
                        )
                        onSaveScore(record)
                        editingStudent = null
                        Toast.makeText(context, "Nilai ${targetStudent.nickName} berhasil disimpan", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    modifier = Modifier.testTag("submit_grade_button")
                ) {
                    Text("Simpan Nilai", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { editingStudent = null }
                ) {
                    Text("Batal", color = TextBlueGrey)
                }
            },
            containerColor = SlateCardSurface
        )
    }

    // Dialog Pratinjau & Aksi Rapor Imtihan PDF per Santri (Khusus Admin)
    if (canCreateRapor) {
        selectedImtihanStudent?.let { targetStudent ->
            ImtihanRaporPdfActionDialog(
                currentUser = currentUser,
                student = targetStudent,
                allStudents = students,
                madinScores = madinScores,
                masterKitabs = masterKitabs,
                madinClassConfigs = madinClassConfigs,
                attendanceRecords = attendanceRecords,
                madinAttendanceRecords = madinAttendanceRecords,
                disciplineViolations = disciplineViolations,
                institution = institution,
                onSaveBatchMadinScores = onBatchSaveScores,
                onDismiss = { selectedImtihanStudent = null }
            )
        }
    }
}
