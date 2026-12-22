package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Gender
import com.example.data.model.PocketMoneyControlPolicyConfig
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.PocketMoneyType
import com.example.data.model.ScheduledDeductionScheme
import com.example.data.model.Student
import com.example.data.model.UserProfile
import com.example.data.model.computeEffectiveStudentPendingDebt
import com.example.data.model.computeEffectiveStudentPocketMoneyBalance
import com.example.data.repository.SimpRepository
import com.example.ui.theme.*
import com.example.util.WhatsAppIntentDispatcher

@Composable
fun WeeklyAutoDeductionSubmenuSection(
    currentUser: UserProfile,
    students: List<Student>,
    transactions: List<PocketMoneyTransaction>,
    externalSearchQuery: String = "",
    onOpenKas2rbPoolMenu: () -> Unit = {},
    headerContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val repo = remember { SimpRepository.getInstance() }
    val isAutoEnabled by repo.weeklyAutoDeduct2rbEnabled.collectAsState()
    val controlPolicy by repo.pocketMoneyControlPolicy.collectAsState()
    val studentControlPolicies by repo.studentPocketMoneyControlPolicies.collectAsState()
    val allInvoices by repo.invoices.collectAsState()

    val currentCycleKey = remember { repo.getCurrentMingguMalamSeninCycleKey() }
    val nextScheduleLabel = remember { repo.getNextMingguMalamSeninDisplayLabel() }

    // Trigger otomatis jika hari ini adalah Hari Minggu Malam Senin dan fitur aktif
    LaunchedEffect(isAutoEnabled, currentCycleKey) {
        if (isAutoEnabled) {
            val autoCount = repo.checkAndRunAutoWeekly2rbIfMingguMalamSenin()
            if (autoCount > 0) {
                Toast.makeText(
                    context,
                    "⚡ Potong Saldo Otomatis Mingguan (Minggu Malam Senin) Rp 2.000 berhasil dijalankan untuk $autoCount santri Putra & Putri!",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    var selectedGenderFilter by remember { mutableStateOf<Gender?>(null) }
    var statusFilter by remember { mutableStateOf("ALL") } // "ALL", "DEDUCTED", "PENDING"
    var searchQuery by remember { mutableStateOf("") }
    var isBatchProcessing by remember { mutableStateOf(false) }
    var processingStudentIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBroadcastWeeklyWaDialog by remember { mutableStateOf(false) }
    var studentForWeeklyLimitDialog by remember { mutableStateOf<Student?>(null) }
    val actionCooldownMap = remember { mutableMapOf<String, Long>() }

    fun canTriggerAction(actionKey: String, cooldownMs: Long = 800L): Boolean {
        val now = System.currentTimeMillis()
        val prev = actionCooldownMap[actionKey]
        if (prev != null && (now - prev) < cooldownMs) return false
        actionCooldownMap[actionKey] = now
        return true
    }

    // Map saldo aktif per santri
    val studentBalanceMap = remember(students, transactions) {
        students.associate { st ->
            st.id to computeEffectiveStudentPocketMoneyBalance(st, transactions)
        }
    }

    // Map hutang PENDING_REPAYMENT per santri
    val studentDebtMap = remember(students, transactions) {
        students.associate { st ->
            st.id to computeEffectiveStudentPendingDebt(st, transactions)
        }
    }

    // Set ID santri yang sudah dipotong Rp 2.000 pada siklus minggu ini (Minggu Malam Senin)
    val deductedStudentIdsThisWeek = remember(students, transactions, currentCycleKey) {
        students
            .filter { st ->
                transactions.any { tx ->
                    tx.studentId == st.id &&
                        tx.type == PocketMoneyType.OUT &&
                        !tx.isArchivedDepleted &&
                        (tx.referenceNo.contains("AUTO2RB/$currentCycleKey") ||
                            (tx.categoryPurpose.contains("Potong Otomatis Mingguan", ignoreCase = true) &&
                                tx.notes.contains(currentCycleKey)))
                }
            }
            .map { it.id }
            .toSet()
    }

    val putraStudents = remember(students) { students.filter { it.gender == Gender.PUTRA } }
    val putriStudents = remember(students) { students.filter { it.gender == Gender.PUTRI } }
    val deductedPutraCount = remember(putraStudents, deductedStudentIdsThisWeek) {
        putraStudents.count { it.id in deductedStudentIdsThisWeek }
    }
    val deductedPutriCount = remember(putriStudents, deductedStudentIdsThisWeek) {
        putriStudents.count { it.id in deductedStudentIdsThisWeek }
    }
    val totalDeductedCount = deductedStudentIdsThisWeek.size
    val totalRemainingCount = (students.size - totalDeductedCount).coerceAtLeast(0)
    val totalCollectedRupiah = totalDeductedCount * 2_000L

    val filteredStudents = remember(
        students,
        selectedGenderFilter,
        statusFilter,
        searchQuery,
        externalSearchQuery,
        deductedStudentIdsThisWeek
    ) {
        val q = searchQuery.trim()
        val extQ = externalSearchQuery.trim()
        students.filter { st ->
            val matchGender = selectedGenderFilter == null || st.gender == selectedGenderFilter
            val isDeducted = st.id in deductedStudentIdsThisWeek
            val matchStatus = when (statusFilter) {
                "DEDUCTED" -> isDeducted
                "PENDING" -> !isDeducted
                else -> true
            }
            val matchQuery = q.isEmpty() ||
                st.fullName.contains(q, ignoreCase = true) ||
                st.nickName.contains(q, ignoreCase = true) ||
                st.nis.contains(q, ignoreCase = true) ||
                st.className.contains(q, ignoreCase = true)
            val matchExternal = extQ.isEmpty() ||
                st.fullName.contains(extQ, ignoreCase = true) ||
                st.nickName.contains(extQ, ignoreCase = true) ||
                st.nis.contains(extQ, ignoreCase = true) ||
                st.className.contains(extQ, ignoreCase = true)
            matchGender && matchStatus && matchQuery && matchExternal
        }
    }

    // Riwayat transaksi potong otomatis mingguan Rp 2.000
    val weekly2rbHistory = remember(transactions, externalSearchQuery) {
        val extQ = externalSearchQuery.trim()
        transactions.filter { tx ->
            val isWeekly2rb = tx.referenceNo.startsWith("AUTO2RB/") ||
                tx.categoryPurpose.contains("Potong Otomatis Mingguan", ignoreCase = true)
            val matchExternal = extQ.isEmpty() ||
                tx.studentName.contains(extQ, ignoreCase = true) ||
                tx.referenceNo.contains(extQ, ignoreCase = true) ||
                tx.recordedBy.contains(extQ, ignoreCase = true) ||
                tx.notes.contains(extQ, ignoreCase = true)
            isWeekly2rb && matchExternal
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .testTag("weekly_auto_deduction_2rb_submenu"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        if (headerContent != null) {
            item {
                headerContent()
            }
        }

        // 1. KARTU UTAMA SUBMENU: POTONG 2RB MINGGUAN
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = EmeraldPrimary),
                border = BorderStroke(1.2.dp, GoldAccent.copy(alpha = 0.65f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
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
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(GoldAccent.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.EventRepeat,
                                    contentDescription = null,
                                    tint = GoldAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Potong 2rb Mingguan",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                                Text(
                                    text = "Minggu Malam Senin • Putra & Putri",
                                    fontSize = 10.5.sp,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = GoldContainer
                        ) {
                            Text(
                                text = "Rp 2.000/mgg",
                                color = GoldAccent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.2f))

                    // Switch Jadwal Otomatis
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.Black.copy(alpha = 0.2f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isAutoEnabled) "Jadwal Otomatis Aktif" else "Jadwal Otomatis Nonaktif",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isAutoEnabled) GoldAccent else Color.White.copy(alpha = 0.85f)
                                )
                                Text(
                                    text = "Berikutnya: $nextScheduleLabel",
                                    fontSize = 10.sp,
                                    color = Color.White.copy(alpha = 0.8f)
                                )
                            }
                            Switch(
                                checked = isAutoEnabled,
                                onCheckedChange = { enabled ->
                                    repo.setWeeklyAutoDeduct2rbEnabled(enabled)
                                    Toast.makeText(
                                        context,
                                        if (enabled) "Jadwal otomatis aktif" else "Jadwal otomatis nonaktif",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                modifier = Modifier.testTag("weekly_auto_deduct_2rb_switch")
                            )
                        }
                    }

                    // Ringkasan Statistik Singkat
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White.copy(alpha = 0.12f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Terkumpul",
                                    fontSize = 9.5.sp,
                                    color = Color.White.copy(alpha = 0.8f)
                                )
                                Text(
                                    text = SimpRepository.formatRupiah(totalCollectedRupiah),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Black,
                                    color = GoldAccent
                                )
                                Text(
                                    text = "$totalDeductedCount/${students.size} santri",
                                    fontSize = 9.5.sp,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White.copy(alpha = 0.12f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Putra & Putri",
                                    fontSize = 9.5.sp,
                                    color = Color.White.copy(alpha = 0.8f)
                                )
                                Text(
                                    text = "👦 $deductedPutraCount/${putraStudents.size} Putra",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "🧕 $deductedPutriCount/${putriStudents.size} Putri",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    // Link cepat ke Kas 2rb Malam Senin
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.Black.copy(alpha = 0.25f),
                        border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.6f)),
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
                                Text(
                                    text = "Kas 2rb Malam Senin",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GoldAccent
                                )
                                val allPoolTotal = remember(weekly2rbHistory) { weekly2rbHistory.sumOf { it.amount } }
                                Text(
                                    text = SimpRepository.formatRupiah(allPoolTotal),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                            }
                            Button(
                                onClick = onOpenKas2rbPoolMenu,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = GoldAccent,
                                    contentColor = Color.Black
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("open_kas_2rb_pool_from_weekly_btn")
                            ) {
                                Text(
                                    text = "Buka Kas",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            }
        }

        // 1B. JADWAL PENCAIRAN JATAH RUTIN MINGGUAN (MALAM SENIN RP 20.000 & HARI JUMAT RP 15.000) + BROADCAST WA WALI
        item {
            val seninCycleKey = remember { ScheduledDeductionScheme.SENIN_20RB.resolveCycleKey() }
            val jumatCycleKey = remember { ScheduledDeductionScheme.JUMAT_15RB.resolveCycleKey() }
            val seninDoneCount = remember(students, transactions, seninCycleKey) {
                students.count { repo.isScheduledSchemeAlreadyExecuted(it.id, seninCycleKey) }
            }
            val jumatDoneCount = remember(students, transactions, jumatCycleKey) {
                students.count { repo.isScheduledSchemeAlreadyExecuted(it.id, jumatCycleKey) }
            }
            val customWeeklyStudentsCount = remember(studentControlPolicies) {
                studentControlPolicies.values.count { it.isUsingCustomGuardianWeeklyLimit() }
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("weekly_routine_allowance_schedule_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.2.dp, EmeraldPrimary.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Jadwal Jatah Rutin & Pembatasan Jajan",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Malam Senin Rp 20.000 • Hari Jumat Rp 15.000 (Standar Rp 35.000/mgg)",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = EmeraldContainer
                        ) {
                            Text(
                                text = if (customWeeklyStudentsCount > 0) "$customWeeklyStudentsCount Khusus" else "Rp 35rb/mgg",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = EmeraldPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            enabled = !isBatchProcessing,
                            onClick = {
                                if (isBatchProcessing || !canTriggerAction("batch_senin_20rb")) return@Button
                                isBatchProcessing = true
                                try {
                                    val count = repo.executeScheduledDeductionBatch(
                                        scheme = ScheduledDeductionScheme.SENIN_20RB,
                                        genderFilter = selectedGenderFilter,
                                        recordedBy = currentUser.name,
                                        cycleKey = seninCycleKey,
                                        context = context
                                    )
                                    val msg = if (count > 0) {
                                        "✓ Jatah Malam Senin (Rp 20.000) disalurkan ke $count santri & dinotifikasikan ke Wali"
                                    } else {
                                        "Seluruh santri sudah menerima jatah Malam Senin siklus ini"
                                    }
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                } finally {
                                    isBatchProcessing = false
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldPrimary,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("weekly_batch_senin_20rb_btn")
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "Malam Senin • Rp 20rb",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                                Text(
                                    text = "$seninDoneCount/${students.size} selesai",
                                    fontSize = 9.sp,
                                    color = Color.White.copy(alpha = 0.88f)
                                )
                            }
                        }

                        Button(
                            enabled = !isBatchProcessing,
                            onClick = {
                                if (isBatchProcessing || !canTriggerAction("batch_jumat_15rb")) return@Button
                                isBatchProcessing = true
                                try {
                                    val count = repo.executeScheduledDeductionBatch(
                                        scheme = ScheduledDeductionScheme.JUMAT_15RB,
                                        genderFilter = selectedGenderFilter,
                                        recordedBy = currentUser.name,
                                        cycleKey = jumatCycleKey,
                                        context = context
                                    )
                                    val msg = if (count > 0) {
                                        "✓ Jatah Hari Jumat (Rp 15.000) disalurkan ke $count santri & dinotifikasikan ke Wali"
                                    } else {
                                        "Seluruh santri sudah menerima jatah Hari Jumat siklus ini"
                                    }
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                } finally {
                                    isBatchProcessing = false
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GoldAccent,
                                contentColor = Color.Black
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("weekly_batch_jumat_15rb_btn")
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "Hari Jumat • Rp 15rb",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                                Text(
                                    text = "$jumatDoneCount/${students.size} selesai",
                                    fontSize = 9.sp,
                                    color = Color.Black.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { showBroadcastWeeklyWaDialog = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldPrimary),
                        border = BorderStroke(1.dp, EmeraldPrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("weekly_broadcast_all_guardians_wa_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Broadcast WA ke Semua Wali",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Broadcast WA Info Jatah & Limit Jajan ke Semua Wali",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 2. PANEL EKSEKUSI MASSAL
        item {
            val allDone = totalRemainingCount == 0 && students.isNotEmpty()
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, if (allDone) StatusDeductedGreen else StatusPendingOrange.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Potong Massal Rp 2.000",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (allDone) "Semua sudah dipotong" else "$totalRemainingCount belum dipotong",
                                fontSize = 10.5.sp,
                                color = if (allDone) StatusDeductedGreen else StatusWarning,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (allDone) StatusDeductedGreenContainer else StatusPendingOrangeContainer,
                            border = BorderStroke(1.dp, if (allDone) StatusDeductedGreen else StatusWarning)
                        ) {
                            Text(
                                text = if (allDone) "✓ $totalDeductedCount/${students.size} Sudah" else "$totalDeductedCount/${students.size} Sudah",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (allDone) StatusDeductedGreen else StatusWarning,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            enabled = !isBatchProcessing,
                            onClick = {
                                if (isBatchProcessing || !canTriggerAction("batch_all")) return@Button
                                isBatchProcessing = true
                                try {
                                    val count = repo.executeWeeklyAutoDeduction2rbBatch(
                                        genderFilter = null,
                                        recordedBy = currentUser.name,
                                        cycleKey = currentCycleKey
                                    )
                                    val msg = if (count > 0) {
                                        "Dipotong $count santri (${SimpRepository.formatRupiah(count * 2_000L)})"
                                    } else {
                                        "Semua santri sudah dipotong"
                                    }
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                } finally {
                                    isBatchProcessing = false
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (allDone) StatusDeductedGreen else StatusPendingOrange
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .height(46.dp)
                                .testTag("execute_weekly_2rb_all_button")
                        ) {
                            Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Potong Semua",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }

                        if (totalDeductedCount > 0) {
                            OutlinedButton(
                                enabled = !isBatchProcessing,
                                onClick = {
                                    if (isBatchProcessing || !canTriggerAction("cancel_all")) return@OutlinedButton
                                    isBatchProcessing = true
                                    try {
                                        val restored = repo.cancelWeekly2rbBatch(
                                            genderFilter = null,
                                            recordedBy = currentUser.name,
                                            cycleKey = currentCycleKey
                                        )
                                        Toast.makeText(
                                            context,
                                            "Batal $restored santri",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    } finally {
                                        isBatchProcessing = false
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusError),
                                border = BorderStroke(1.dp, StatusError),
                                modifier = Modifier
                                    .weight(0.75f)
                                    .height(46.dp)
                                    .testTag("cancel_weekly_2rb_all_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Batal ($totalDeductedCount)",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            enabled = !isBatchProcessing,
                            onClick = {
                                if (isBatchProcessing || !canTriggerAction("batch_putra")) return@OutlinedButton
                                isBatchProcessing = true
                                try {
                                    val count = repo.executeWeeklyAutoDeduction2rbBatch(
                                        genderFilter = Gender.PUTRA,
                                        recordedBy = currentUser.name,
                                        cycleKey = currentCycleKey
                                    )
                                    val msg = if (count > 0) "$count Putra dipotong" else "Semua Putra sudah"
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                } finally {
                                    isBatchProcessing = false
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldPrimary),
                            border = BorderStroke(1.dp, EmeraldPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .testTag("execute_weekly_2rb_putra_button")
                        ) {
                            Text(
                                text = "👦 Putra ($deductedPutraCount/${putraStudents.size})",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }

                        OutlinedButton(
                            enabled = !isBatchProcessing,
                            onClick = {
                                if (isBatchProcessing || !canTriggerAction("batch_putri")) return@OutlinedButton
                                isBatchProcessing = true
                                try {
                                    val count = repo.executeWeeklyAutoDeduction2rbBatch(
                                        genderFilter = Gender.PUTRI,
                                        recordedBy = currentUser.name,
                                        cycleKey = currentCycleKey
                                    )
                                    val msg = if (count > 0) "$count Putri dipotong" else "Semua Putri sudah"
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                } finally {
                                    isBatchProcessing = false
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = GenZPink),
                            border = BorderStroke(1.dp, GenZPink),
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .testTag("execute_weekly_2rb_putri_button")
                        ) {
                            Text(
                                text = "🧕 Putri ($deductedPutriCount/${putriStudents.size})",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // 3. FILTER & DAFTAR STATUS PER SANTRI (HIJAU = SUDAH DIPOTONG, ORANYE/KUNING = BELUM DIPOTONG)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Status Santri (${filteredStudents.size})",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = StatusDeductedGreenContainer,
                                border = BorderStroke(1.dp, StatusDeductedGreen)
                            ) {
                                Text(
                                    text = "✓ $totalDeductedCount Sudah",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = StatusDeductedGreen,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = StatusPendingOrangeContainer,
                                border = BorderStroke(1.dp, StatusWarning)
                            ) {
                                Text(
                                    text = "● $totalRemainingCount Belum",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = StatusWarning,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            FilterChip(
                                selected = selectedGenderFilter == null && statusFilter == "ALL",
                                onClick = {
                                    selectedGenderFilter = null
                                    statusFilter = "ALL"
                                },
                                label = { Text("Semua (${students.size})", fontSize = 10.5.sp) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedGenderFilter == Gender.PUTRA,
                                onClick = {
                                    selectedGenderFilter = if (selectedGenderFilter == Gender.PUTRA) null else Gender.PUTRA
                                },
                                label = { Text("👦 Putra (${putraStudents.size})", fontSize = 10.5.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = EmeraldPrimary,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedGenderFilter == Gender.PUTRI,
                                onClick = {
                                    selectedGenderFilter = if (selectedGenderFilter == Gender.PUTRI) null else Gender.PUTRI
                                },
                                label = { Text("🧕 Putri (${putriStudents.size})", fontSize = 10.5.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GenZPink,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                        item {
                            FilterChip(
                                selected = statusFilter == "DEDUCTED",
                                onClick = {
                                    statusFilter = if (statusFilter == "DEDUCTED") "ALL" else "DEDUCTED"
                                },
                                label = { Text("✓ Sudah ($totalDeductedCount)", fontSize = 10.5.sp, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = StatusDeductedGreen,
                                    selectedLabelColor = Color.Black
                                )
                            )
                        }
                        item {
                            FilterChip(
                                selected = statusFilter == "PENDING",
                                onClick = {
                                    statusFilter = if (statusFilter == "PENDING") "ALL" else "PENDING"
                                },
                                label = { Text("● Belum ($totalRemainingCount)", fontSize = 10.5.sp, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = StatusWarning,
                                    selectedLabelColor = Color.Black
                                )
                            )
                        }
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Cari santri...", fontSize = 11.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Hapus", modifier = Modifier.size(15.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("weekly_2rb_student_search_input")
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        filteredStudents.forEach { st ->
                            val isDeducted = st.id in deductedStudentIdsThisWeek
                            val stBal = studentBalanceMap[st.id] ?: 0L
                            val stDebt = studentDebtMap[st.id] ?: 0L
                            val isPutra = st.gender == Gender.PUTRA

                            val isStudentProcessing = st.id in processingStudentIds || isBatchProcessing
                            val toggleStudentMark = {
                                if (!isStudentProcessing && canTriggerAction("student_${st.id}", 700L)) {
                                    processingStudentIds = processingStudentIds + st.id
                                    try {
                                        val nowMarked = repo.toggleWeekly2rbForStudent(
                                            studentId = st.id,
                                            recordedBy = currentUser.name,
                                            cycleKey = currentCycleKey
                                        )
                                        Toast.makeText(
                                            context,
                                            if (nowMarked) "✓ ${st.fullName} dipotong Rp 2rb" else "↩️ ${st.fullName} dibatalkan",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    } finally {
                                        processingStudentIds = processingStudentIds - st.id
                                    }
                                }
                            }

                            Surface(
                                enabled = !isStudentProcessing,
                                onClick = toggleStudentMark,
                                shape = RoundedCornerShape(12.dp),
                                color = if (isDeducted) {
                                    StatusDeductedGreenContainer.copy(alpha = 0.38f)
                                } else {
                                    StatusPendingOrangeContainer.copy(alpha = 0.35f)
                                },
                                border = BorderStroke(
                                    1.4.dp,
                                    when {
                                        stDebt > 0L -> StatusError
                                        isDeducted -> StatusDeductedGreen
                                        else -> StatusWarning
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("weekly_2rb_student_row_${st.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isDeducted,
                                        onCheckedChange = { toggleStudentMark() },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = StatusDeductedGreen,
                                            checkmarkColor = Color.Black,
                                            uncheckedColor = StatusWarning
                                        ),
                                        modifier = Modifier.testTag("weekly_2rb_student_checkbox_${st.id}")
                                    )

                                    Spacer(modifier = Modifier.width(4.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = st.fullName,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Surface(
                                                shape = RoundedCornerShape(5.dp),
                                                color = if (isPutra) EmeraldPrimary.copy(alpha = 0.16f) else GenZPink.copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    text = if (isPutra) "Putra" else "Putri",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isPutra) EmeraldPrimary else GenZPink,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        val studentPolicy = studentControlPolicies[st.id] ?: controlPolicy
                                        val setterRoleLabel = studentPolicy.resolvedSetterRoleLabel()
                                        val setterAccent = limitSetterRoleAccent(setterRoleLabel)
                                        Text(
                                            text = "${st.className} • ${SimpRepository.formatRupiah(stBal)}",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "${SimpRepository.formatRupiah(studentPolicy.normalDailyLimit)}/hr • ${SimpRepository.formatRupiah(studentPolicy.weeklySpendingLimit)}/mgg",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = setterAccent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (stDebt > 0L) {
                                            Text(
                                                text = "Hutang: -${SimpRepository.formatRupiah(stDebt)}",
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = StatusError
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(4.dp))

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        IconButton(
                                            onClick = { studentForWeeklyLimitDialog = st },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("weekly_edit_limit_student_${st.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Tune,
                                                contentDescription = "Atur Limit Jajan Mingguan ${st.fullName}",
                                                tint = GoldAccent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }

                                        IconButton(
                                            onClick = {
                                                val dailyLim = repo.getEffectiveDailySpendingLimitForStudent(st.id, stBal)
                                                val (weeklyLim, statusLabel) = repo.getEffectiveWeeklySpendingLimitForStudent(st.id)
                                                val msg = WaMessageTemplateStore.formatPocketMoneyWeeklyScheduleWhatsAppMessage(
                                                    student = st,
                                                    dailyLimit = dailyLim,
                                                    currentBalance = stBal,
                                                    officerName = currentUser.name,
                                                    context = context,
                                                    weeklyLimit = weeklyLim,
                                                    weeklyLimitStatusLabel = statusLabel
                                                )
                                                WhatsAppIntentDispatcher.sendNotification(
                                                    context = context,
                                                    phoneNumber = st.guardianPhone,
                                                    message = msg,
                                                    chooserTitle = "Kirim Info ke WA Wali ${st.fullName}"
                                                )
                                            },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("weekly_send_wa_guardian_${st.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Send,
                                                contentDescription = "Kirim Info Uang Saku ke WA Wali ${st.fullName}",
                                                tint = EmeraldPrimary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }

                                        if (isDeducted) {
                                            Surface(
                                                onClick = toggleStudentMark,
                                                shape = RoundedCornerShape(8.dp),
                                                color = StatusDeductedGreenContainer,
                                                border = BorderStroke(1.dp, StatusDeductedGreen),
                                                modifier = Modifier.testTag("weekly_2rb_student_action_${st.id}")
                                            ) {
                                                Text(
                                                    text = "✓ Sudah • Batal",
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = StatusDeductedGreen,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                                )
                                            }
                                        } else {
                                            Button(
                                                onClick = toggleStudentMark,
                                                shape = RoundedCornerShape(8.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = StatusWarning,
                                                    contentColor = Color.Black
                                                ),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                modifier = Modifier
                                                    .height(34.dp)
                                                    .testTag("weekly_2rb_student_action_${st.id}")
                                            ) {
                                                Text("Belum • Potong", fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. RIWAYAT POTONG 2RB
        if (weekly2rbHistory.isNotEmpty()) {
            item {
                Text(
                    text = "Riwayat 2rb (${weekly2rbHistory.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            items(weekly2rbHistory.take(25), key = { it.id }) { trx ->
                val isPending = trx.status == PocketMoneyTransaction.STATUS_PENDING_REPAYMENT
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        if (isPending) StatusError else StatusDeductedGreen.copy(alpha = 0.5f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = trx.studentName,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = trx.date,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (isPending) {
                                Text(
                                    text = "Hutang: ${SimpRepository.formatRupiah(trx.remainingDebt)}",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = StatusError
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "-${SimpRepository.formatRupiah(trx.amount)}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                color = StatusError
                            )
                            IconButton(
                                onClick = {
                                    if (repo.deletePocketMoneyTransaction(trx.id, currentUser.name)) {
                                        Toast.makeText(
                                            context,
                                            "Riwayat dihapus",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("delete_weekly_2rb_history_${trx.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Hapus Riwayat",
                                    tint = StatusError,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBroadcastWeeklyWaDialog) {
        BulkWhatsAppBroadcastDialog(
            invoices = allInvoices,
            students = students,
            pocketMoneyTransactions = transactions,
            initialCategory = WaNotificationCategory.POCKET_MONEY_WEEKLY_SCHEDULE,
            onDismiss = { showBroadcastWeeklyWaDialog = false },
            onBroadcastCompleted = { count ->
                showBroadcastWeeklyWaDialog = false
                if (count > 0) {
                    Toast.makeText(
                        context,
                        "✓ Info jatah mingguan & limit jajan dibagikan ke $count Wali Santri",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )
    }

    studentForWeeklyLimitDialog?.let { st ->
        val currentStPolicy = studentControlPolicies[st.id] ?: controlPolicy
        val stBalance = studentBalanceMap[st.id] ?: 0L
        var weeklyLimitText by remember(st.id) { mutableStateOf(currentStPolicy.weeklySpendingLimit.toString()) }
        var selectedWeeklyLimit by remember(st.id) { mutableStateOf(currentStPolicy.weeklySpendingLimit) }
        var isCustomGuardian by remember(st.id) { mutableStateOf(currentStPolicy.isUsingCustomGuardianWeeklyLimit()) }

        AlertDialog(
            onDismissRequest = { studentForWeeklyLimitDialog = null },
            title = {
                Text(
                    text = "Limit Jajan Mingguan • ${st.nickName.ifBlank { st.fullName }}",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Standar Pondok Rp 35.000/minggu (Malam Senin Rp 20rb + Jumat Rp 15rb). Pilih preset atau masukkan nominal khusus permintaan Wali Santri:",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PocketMoneyControlPolicyConfig.WEEKLY_LIMIT_PRESETS.forEach { preset ->
                            val selected = selectedWeeklyLimit == preset
                            val lbl = when (preset) {
                                25_000L -> "25rb Hemat"
                                35_000L -> "35rb Standar"
                                else -> "30rb"
                            }
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedWeeklyLimit = preset
                                    weeklyLimitText = preset.toString()
                                    isCustomGuardian =
                                        preset != PocketMoneyControlPolicyConfig.DEFAULT_WEEKLY_SPENDING_LIMIT
                                },
                                label = { Text(lbl, fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("weekly_dialog_preset_$preset")
                            )
                        }
                    }
                    OutlinedTextField(
                        value = weeklyLimitText,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }.take(7)
                            weeklyLimitText = digits
                            digits.toLongOrNull()?.takeIf { it > 0L }?.let {
                                selectedWeeklyLimit = it
                                if (it != PocketMoneyControlPolicyConfig.DEFAULT_WEEKLY_SPENDING_LIMIT) {
                                    isCustomGuardian = true
                                }
                            }
                        },
                        label = { Text("Nominal Maksimal Mingguan (Rp)", fontSize = 11.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("weekly_dialog_custom_input")
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Pembatasan Khusus Permintaan Wali",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = isCustomGuardian,
                            onCheckedChange = { isCustomGuardian = it },
                            modifier = Modifier.testTag("weekly_dialog_custom_guardian_switch")
                        )
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            val finalLimit = (weeklyLimitText.toLongOrNull() ?: selectedWeeklyLimit).coerceAtLeast(5_000L)
                            val customFlag = isCustomGuardian || finalLimit != PocketMoneyControlPolicyConfig.DEFAULT_WEEKLY_SPENDING_LIMIT
                            repo.updateStudentWeeklySpendingLimit(st.id, finalLimit, customFlag)
                            Toast.makeText(
                                context,
                                "✓ Limit mingguan ${st.fullName}: ${SimpRepository.formatRupiah(finalLimit)}/mgg disimpan",
                                Toast.LENGTH_SHORT
                            ).show()
                            studentForWeeklyLimitDialog = null
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("weekly_dialog_save_only_btn")
                    ) {
                        Text("Simpan", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            val finalLimit = (weeklyLimitText.toLongOrNull() ?: selectedWeeklyLimit).coerceAtLeast(5_000L)
                            val customFlag = isCustomGuardian || finalLimit != PocketMoneyControlPolicyConfig.DEFAULT_WEEKLY_SPENDING_LIMIT
                            repo.updateStudentWeeklySpendingLimit(st.id, finalLimit, customFlag)
                            val dailyLim = repo.getEffectiveDailySpendingLimitForStudent(st.id, stBalance)
                            val statusLabel = if (customFlag) {
                                PocketMoneyControlPolicyConfig.CUSTOM_GUARDIAN_WEEKLY_LIMIT_STATUS_LABEL
                            } else {
                                PocketMoneyControlPolicyConfig.STANDARD_WEEKLY_LIMIT_STATUS_LABEL
                            }
                            val msg = WaMessageTemplateStore.formatPocketMoneyWeeklyScheduleWhatsAppMessage(
                                student = st,
                                dailyLimit = dailyLim,
                                currentBalance = stBalance,
                                officerName = currentUser.name,
                                context = context,
                                weeklyLimit = finalLimit,
                                weeklyLimitStatusLabel = statusLabel
                            )
                            WhatsAppIntentDispatcher.sendNotification(
                                context = context,
                                phoneNumber = st.guardianPhone,
                                message = msg,
                                chooserTitle = "Kirim Info Limit Jajan ke WA Wali ${st.fullName}"
                            )
                            studentForWeeklyLimitDialog = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("weekly_dialog_save_and_wa_btn")
                    ) {
                        Text("Simpan & WA", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { studentForWeeklyLimitDialog = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Batal")
                }
            }
        )
    }
}
