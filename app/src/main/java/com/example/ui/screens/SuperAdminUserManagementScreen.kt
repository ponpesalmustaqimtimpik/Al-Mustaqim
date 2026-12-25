package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Gender
import com.example.data.model.Student
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.ui.theme.*

@Composable
fun SuperAdminUserManagementScreen(
    currentUser: UserProfile,
    students: List<Student>,
    managedUsers: List<UserProfile>,
    onSaveStudentCredentials: (
        studentId: String,
        studentUsername: String,
        studentPassword: String,
        guardianUsername: String,
        guardianPassword: String
    ) -> Unit,
    onGenerateStudentCredentials: (studentId: String, useRandomPin: Boolean) -> Unit,
    onResetStudentCredentialsToDefault: (studentId: String) -> Unit,
    onBatchGenerateOrResetAllStudents: (useRandomPin: Boolean) -> Unit,
    onUpdateManagedUser: (
        userId: String,
        newRole: UserRole,
        newTitle: String,
        newUsername: String,
        newPassword: String,
        isActive: Boolean
    ) -> Unit,
    onAddManagedUser: (
        name: String,
        email: String,
        phone: String,
        role: UserRole,
        titleOrSubject: String,
        username: String,
        password: String
    ) -> Unit,
    onSimulateRole: (UserRole) -> Unit = {}
) {
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        "Santri & Wali (${students.size * 2})" to Icons.Default.Key,
        "Staf & Role (${managedUsers.size})" to Icons.Default.ManageAccounts,
        "8 Role RBAC" to Icons.Default.VerifiedUser
    )

    val headerAndTabsContent: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Compact Hero Header Card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                shape = RoundedCornerShape(14.dp),
                shadowElevation = 2.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFF4C1D95),
                                    Color(0xFF6B21A8),
                                    EmeraldPrimary
                                )
                            )
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AdminPanelSettings,
                                        contentDescription = null,
                                        tint = GoldAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Kelola Akun & Role",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = GoldAccent
                                        ) {
                                            Text(
                                                text = "SUPER ADMIN",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(0xFF3B0764),
                                                softWrap = false,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "8 Role, staf, santri & wali",
                                        fontSize = 10.sp,
                                        color = Color.White.copy(alpha = 0.9f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Quick KPI Chips
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SuperAdminHeaderKpiPill(
                                label = "Akun Santri",
                                value = "${students.size} User",
                                modifier = Modifier.weight(1f)
                            )
                            SuperAdminHeaderKpiPill(
                                label = "Akun Wali",
                                value = "${students.size} User",
                                modifier = Modifier.weight(1f)
                            )
                            SuperAdminHeaderKpiPill(
                                label = "Akun Staf",
                                value = "${managedUsers.size} User",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 3-Tab Selector Row (Mengikuti Scroll)
            ScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                edgePadding = 0.dp,
                containerColor = Color.Transparent,
                contentColor = Color(0xFF6B21A8),
                divider = {}
            ) {
                tabs.forEachIndexed { index, (title, icon) ->
                    val selected = selectedTabIndex == index
                    Tab(
                        selected = selected,
                        onClick = { selectedTabIndex = index },
                        modifier = Modifier
                            .padding(end = 6.dp, bottom = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (selected) Color(0xFF6B21A8).copy(alpha = 0.16f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            )
                            .testTag("superadmin_tab_$index")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (selected) Color(0xFF6B21A8) else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = title,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                softWrap = false,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("super_admin_user_management_screen")
    ) {
        when (selectedTabIndex) {
            0 -> SantriAndGuardianCredentialsTab(
                students = students,
                currentUser = currentUser,
                onSaveStudentCredentials = onSaveStudentCredentials,
                onGenerateStudentCredentials = onGenerateStudentCredentials,
                onResetStudentCredentialsToDefault = onResetStudentCredentialsToDefault,
                onBatchGenerateOrResetAllStudents = onBatchGenerateOrResetAllStudents,
                headerContent = headerAndTabsContent
            )
            1 -> StaffAndUserRoleManagementTab(
                managedUsers = managedUsers,
                currentUser = currentUser,
                onUpdateManagedUser = onUpdateManagedUser,
                onAddManagedUser = onAddManagedUser,
                headerContent = headerAndTabsContent
            )
            2 -> RbacRoleMatrixInspectorTab(
                currentUser = currentUser,
                onSimulateRole = onSimulateRole,
                headerContent = headerAndTabsContent
            )
        }
    }
}

@Composable
private fun SuperAdminHeaderKpiPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = Color.White.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 12.sp,
                color = GoldAccent,
                softWrap = false,
                maxLines = 1
            )
            Text(
                text = label,
                fontSize = 9.sp,
                color = Color.White.copy(alpha = 0.9f),
                softWrap = false,
                maxLines = 1
            )
        }
    }
}

@Composable
fun SantriAndGuardianCredentialsTab(
    students: List<Student>,
    currentUser: UserProfile,
    onSaveStudentCredentials: (
        studentId: String,
        studentUsername: String,
        studentPassword: String,
        guardianUsername: String,
        guardianPassword: String
    ) -> Unit,
    onGenerateStudentCredentials: (studentId: String, useRandomPin: Boolean) -> Unit,
    onResetStudentCredentialsToDefault: (studentId: String) -> Unit,
    onBatchGenerateOrResetAllStudents: (useRandomPin: Boolean) -> Unit,
    headerContent: (@Composable () -> Unit)? = null
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var genderFilter by remember { mutableStateOf("Semua") }
    var editingStudentId by remember { mutableStateOf<String?>(students.firstOrNull()?.id) }
    var copiedNoticeStudentId by remember { mutableStateOf<String?>(null) }

    val filteredStudents = remember(students, searchQuery, genderFilter) {
        val q = searchQuery.trim()
        students.filter { st ->
            val matchesGender = when (genderFilter) {
                "Putra" -> st.gender == Gender.PUTRA
                "Putri" -> st.gender == Gender.PUTRI
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                st.fullName.contains(q, ignoreCase = true) ||
                st.nis.contains(q, ignoreCase = true) ||
                st.guardianName.contains(q, ignoreCase = true) ||
                st.effectiveStudentUsername.contains(q, ignoreCase = true) ||
                st.effectiveGuardianUsername.contains(q, ignoreCase = true)
            matchesGender && matchesQuery
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("santri_guardian_credentials_tab"),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (headerContent != null) {
            item {
                headerContent()
            }
        }
        // Batch Generate & Batch Reset Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, GenZPurple.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Default.AutoFixHigh,
                                contentDescription = null,
                                tint = GenZPurple,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Generator & Reset Massal Akun Santri / Wali",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Generate PIN sementara baru atau reset seluruh ${students.size} pasang akun (hanya hash PBKDF2 disimpan)",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onBatchGenerateOrResetAllStudents(true) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("batch_generate_all_credentials_button"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6B21A8)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Generate PIN Baru Semua", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = { onBatchGenerateOrResetAllStudents(false) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("batch_reset_all_credentials_button"),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFF6B21A8)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF6B21A8)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Reset Default Semua", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Button(
                        onClick = {
                            val pdfFile = com.example.util.PdfReportGenerator.generateAllStudentsDirectoryPdf(
                                context = context,
                                students = students,
                                adminUser = currentUser
                            )
                            if (pdfFile != null && pdfFile.exists()) {
                                android.widget.Toast.makeText(context, "📄 Buku Induk PDF (${students.size} Santri) Berhasil Diekspor: ${pdfFile.name}", android.widget.Toast.LENGTH_LONG).show()
                                com.example.util.PdfReportGenerator.openPdfFile(context, pdfFile)
                            } else {
                                android.widget.Toast.makeText(context, "Gagal Meng-generate PDF Buku Induk Santri", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("superadmin_export_all_students_pdf_button"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = GenZIndigoPrimary),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ekspor PDF Buku Induk Santri (${students.size} Santri)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Search & Filter Bar
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Mau Cari apa?", fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = EmeraldPrimary) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Bersihkan")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("superadmin_student_cred_search_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("Semua", "Putra", "Putri").forEach { filter ->
                        val selected = genderFilter == filter
                        FilterChip(
                            selected = selected,
                            onClick = { genderFilter = filter },
                            label = { Text(filter, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                            leadingIcon = if (selected) {
                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp)) }
                            } else null
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = "${filteredStudents.size} Santri",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        items(filteredStudents, key = { it.id }) { student ->
            val isExpanded = editingStudentId == student.id
            var stUsername by remember(student.id, student.studentUsername, student.credentialsUpdatedAt) {
                mutableStateOf(student.effectiveStudentUsername)
            }
            var stPassword by remember(student.id, student.credentialsUpdatedAt) {
                mutableStateOf("")
            }
            var grdUsername by remember(student.id, student.guardianUsername, student.credentialsUpdatedAt) {
                mutableStateOf(student.effectiveGuardianUsername)
            }
            var grdPassword by remember(student.id, student.credentialsUpdatedAt) {
                mutableStateOf("")
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("superadmin_student_cred_card_${student.id}"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    width = if (isExpanded) 1.5.dp else 1.dp,
                    color = if (isExpanded) Color(0xFF6B21A8) else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    // Student & Guardian Header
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
                                shape = CircleShape,
                                color = if (student.gender == Gender.PUTRA) EmeraldContainer else GenZPinkContainer,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = student.nickName.take(1).uppercase(),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (student.gender == Gender.PUTRA) EmeraldPrimary else GenZPink
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = student.fullName,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = "NIS: ${student.nis} • ${student.className} • Wali: ${student.guardianName}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val text = "Username Akun Al-Mustaqim - ${student.fullName}\n" +
                                    "Santri: User = ${student.effectiveStudentUsername}\n" +
                                    "Wali Santri: User = ${student.effectiveGuardianUsername}\n" +
                                    "(Gunakan tombol Reset Sandi jika perlu sandi sementara baru)"
                                clipboard?.setPrimaryClip(ClipData.newPlainText("Username Santri & Wali", text))
                                copiedNoticeStudentId = student.id
                            },
                            modifier = Modifier.testTag("copy_cred_${student.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Salin Username",
                                tint = Color(0xFF6B21A8),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Live Credentials Summary Badges
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            color = EmeraldContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f))
                        ) {
                            Column(modifier = Modifier.padding(9.dp)) {
                                Text(
                                    text = "🎓 AKUN SANTRI",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = EmeraldPrimary
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "User: ${student.effectiveStudentUsername}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    text = if (student.isStudentPasswordConfigured) "Sandi: •••••••• (terenkripsi)" else "Sandi: Belum diatur",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            color = GoldContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, GoldDark.copy(alpha = 0.35f))
                        ) {
                            Column(modifier = Modifier.padding(9.dp)) {
                                Text(
                                    text = "👪 AKUN WALI SANTRI",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = GoldDark
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "User: ${student.effectiveGuardianUsername}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    text = if (student.isGuardianPasswordConfigured) "Sandi: •••••••• (terenkripsi)" else "Sandi: Belum diatur",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }

                    if (copiedNoticeStudentId == student.id) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "📋 Kredensial Santri & Wali berhasil disalin",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF6B21A8)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Direct Action Row: Generate PIN Baru | Reset Default | Edit Manual
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { onGenerateStudentCredentials(student.id, true) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("quick_generate_cred_${student.id}"),
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = GenZPurple.copy(alpha = 0.2f),
                                contentColor = GenZPurple
                            )
                        ) {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Generate", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = { onResetStudentCredentialsToDefault(student.id) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("quick_reset_cred_${student.id}"),
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reset Sandi", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }

                        Button(
                            onClick = { editingStudentId = if (isExpanded) null else student.id },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("toggle_manual_edit_${student.id}"),
                            shape = RoundedCornerShape(9.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isExpanded) "Tutup" else "Ubah Manual", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    // Expandable Manual Credential Editor
                    AnimatedVisibility(visible = isExpanded && currentUser.role.canManageUserCredentials) {
                        Column(modifier = Modifier.padding(top = 12.dp)) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = "Edit Manual Kredensial Santri (${student.fullName})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = stUsername,
                                    onValueChange = { stUsername = it },
                                    label = { Text("User Santri", fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                OutlinedTextField(
                                    value = stPassword,
                                    onValueChange = { stPassword = it },
                                    label = { Text("Sandi Baru Santri", fontSize = 11.sp) },
                                    placeholder = { Text("Kosongkan = tetap", fontSize = 10.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = "Edit Manual(${student.guardianName})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = GoldDark
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = grdUsername,
                                    onValueChange = { grdUsername = it },
                                    label = { Text("User Wali", fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                OutlinedTextField(
                                    value = grdPassword,
                                    onValueChange = { grdPassword = it },
                                    label = { Text("Sandi Baru Wali", fontSize = 11.sp) },
                                    placeholder = { Text("Kosongkan = tetap", fontSize = 10.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Button(
                                onClick = {
                                    onSaveStudentCredentials(student.id, stUsername, stPassword, grdUsername, grdPassword)
                                    stPassword = ""
                                    grdPassword = ""
                                    editingStudentId = null
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("save_manual_cred_${student.id}"),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6B21A8))
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Simpan Perubahan", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Ditetapkan oleh: ${student.credentialsCreatedBy} • Diperbarui: ${student.credentialsUpdatedAt}",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun StaffAndUserRoleManagementTab(
    managedUsers: List<UserProfile>,
    currentUser: UserProfile,
    onUpdateManagedUser: (
        userId: String,
        newRole: UserRole,
        newTitle: String,
        newUsername: String,
        newPassword: String,
        isActive: Boolean
    ) -> Unit,
    onAddManagedUser: (
        name: String,
        email: String,
        phone: String,
        role: UserRole,
        titleOrSubject: String,
        username: String,
        password: String
    ) -> Unit,
    headerContent: (@Composable () -> Unit)? = null
) {
    var showCreateUserForm by remember { mutableStateOf(false) }
    var selectedRoleFilter by remember { mutableStateOf<UserRole?>(null) }
    var editingUserId by remember { mutableStateOf<String?>(null) }

    // New user creation states
    var newName by remember { mutableStateOf("") }
    var newEmail by remember { mutableStateOf("") }
    var newPhone by remember { mutableStateOf("") }
    var newRole by remember { mutableStateOf(UserRole.ADMIN) }
    var newTitle by remember { mutableStateOf("") }
    var newUsername by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }

    val filteredUsers = remember(managedUsers, selectedRoleFilter) {
        if (selectedRoleFilter == null) {
            managedUsers
        } else {
            managedUsers.filter { it.role == selectedRoleFilter }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("staff_user_role_management_tab"),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (headerContent != null) {
            item {
                headerContent()
            }
        }
        // Add New User & Assign Role Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, Color(0xFF6B21A8).copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Default.PersonAdd,
                                contentDescription = null,
                                tint = Color(0xFF6B21A8)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Tetapkan Role",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp,
                                    color = Color(0xFF6B21A8)
                                )
                                Text(
                                    text = "Buat akun",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        FilledTonalButton(
                            onClick = { showCreateUserForm = !showCreateUserForm },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("superadmin_toggle_add_user_form")
                        ) {
                            Icon(
                                imageVector = if (showCreateUserForm) Icons.Default.Close else Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (showCreateUserForm) "Tutup" else "Buat Akun", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    AnimatedVisibility(visible = showCreateUserForm) {
                        Column(modifier = Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            OutlinedTextField(
                                value = newName,
                                onValueChange = {
                                    newName = it
                                    if (newUsername.isBlank()) {
                                        val slug = it.trim().substringBefore(" ").lowercase().replace(Regex("[^a-z0-9]"), "")
                                        if (slug.isNotEmpty()) {
                                            newUsername = "${newRole.code}.$slug"
                                            newPassword = "${slug}123"
                                        }
                                    }
                                },
                                label = { Text("Nama Lengkap", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("new_user_name_input"),
                                shape = RoundedCornerShape(10.dp)
                            )

                            Text(
                                text = "Pilih Role:",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF6B21A8)
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                UserRole.entries.forEach { r ->
                                    val selected = newRole == r
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            newRole = r
                                            if (newTitle.isBlank()) newTitle = r.description.ifBlank { r.title }
                                        },
                                        label = { Text(r.title, fontSize = 11.sp) },
                                        leadingIcon = if (selected) {
                                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                        } else null
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = newUsername,
                                    onValueChange = { newUsername = it },
                                    label = { Text("Username Login", fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("new_user_username_input"),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                OutlinedTextField(
                                    value = newPassword,
                                    onValueChange = { newPassword = it },
                                    label = { Text("Password Login", fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("new_user_password_input"),
                                    shape = RoundedCornerShape(10.dp)
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = newTitle,
                                    onValueChange = { newTitle = it },
                                    label = { Text("Jabatan", fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                OutlinedTextField(
                                    value = newPhone,
                                    onValueChange = { newPhone = it },
                                    label = { Text("No. WhatsApp", fontSize = 10.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                            }

                            Button(
                                onClick = {
                                    onAddManagedUser(newName, newEmail, newPhone, newRole, newTitle, newUsername, newPassword)
                                    newName = ""
                                    newEmail = ""
                                    newPhone = ""
                                    newTitle = ""
                                    newUsername = ""
                                    newPassword = ""
                                    showCreateUserForm = false
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("submit_new_managed_user_button"),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6B21A8))
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Simpan Akun", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        // Filter by Role Chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = selectedRoleFilter == null,
                    onClick = { selectedRoleFilter = null },
                    label = { Text("Semua Role (${managedUsers.size})", fontSize = 11.sp) }
                )
                UserRole.entries.forEach { role ->
                    val count = managedUsers.count { it.role == role }
                    FilterChip(
                        selected = selectedRoleFilter == role,
                        onClick = { selectedRoleFilter = if (selectedRoleFilter == role) null else role },
                        label = { Text("${role.title} ($count)", fontSize = 11.sp) }
                    )
                }
            }
        }

        // Managed Users List
        items(filteredUsers, key = { it.id }) { user ->
            val isExpanded = editingUserId == user.id
            var selectedRole by remember(user.id, user.role) { mutableStateOf(user.role) }
            var editTitle by remember(user.id, user.titleOrSubject) {
                mutableStateOf(
                    user.titleOrSubject?.takeIf { it.isNotBlank() } ?: user.role.description.ifBlank { user.role.title }
                )
            }
            var editUsername by remember(user.id, user.username) { mutableStateOf(user.effectiveUsername) }
            var editPassword by remember(user.id, user.updatedAt) { mutableStateOf("") }
            var editActive by remember(user.id, user.isActive) { mutableStateOf(user.isActive) }

            val roleBadgeColor = roleColorFor(user.role)

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("managed_user_card_${user.id}"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    width = if (isExpanded) 1.5.dp else 1.dp,
                    color = if (isExpanded) roleBadgeColor else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(roleBadgeColor.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = roleIconFor(user.role),
                                    contentDescription = null,
                                    tint = roleBadgeColor,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = user.name,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (user.isActive) StatusSuccessContainer else StatusErrorContainer
                                    ) {
                                        Text(
                                            text = if (user.isActive) "AKTIF" else "NONAKTIF",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (user.isActive) StatusSuccess else StatusError,
                                            softWrap = false,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${user.role.title} • ${user.titleOrSubject ?: "-"}",
                                    fontSize = 11.sp,
                                    color = roleBadgeColor,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        FilledTonalButton(
                            onClick = { editingUserId = if (isExpanded) null else user.id },
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("edit_managed_user_btn_${user.id}")
                        ) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ManageAccounts,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isExpanded) "Tutup" else "Atur Role",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                softWrap = false,
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Credentials & Menu Summary Strip
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "User: ${user.effectiveUsername} | Sandi: ${if (user.isPasswordEncrypted) "•••••••• (terenkripsi)" else "••••••••"}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${user.role.bottomBarMenuLabels.size} Menu Utama",
                                fontSize = 10.sp,
                                color = EmeraldPrimary,
                                fontWeight = FontWeight.SemiBold,
                                softWrap = false,
                                maxLines = 1
                            )
                        }
                    }

                    AnimatedVisibility(visible = isExpanded && currentUser.role.canManageUserCredentials) {
                        Column(
                            modifier = Modifier.padding(top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Text(
                                text = "Ubah Role:",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF6B21A8)
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                UserRole.entries.forEach { candidateRole ->
                                    val isRoleSelected = selectedRole == candidateRole
                                    FilterChip(
                                        selected = isRoleSelected,
                                        onClick = { selectedRole = candidateRole },
                                        label = { Text(candidateRole.title, fontSize = 11.sp) },
                                        leadingIcon = if (isRoleSelected) {
                                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                        } else null,
                                        modifier = Modifier.testTag("assign_role_${user.id}_${candidateRole.code}")
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = editTitle,
                                onValueChange = { editTitle = it },
                                label = { Text("Jabatan", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = editUsername,
                                    onValueChange = { editUsername = it },
                                    label = { Text("Username Login", fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                OutlinedTextField(
                                    value = editPassword,
                                    onValueChange = { editPassword = it },
                                    label = { Text("Sandi Baru (Opsional)", fontSize = 11.sp) },
                                    placeholder = { Text("Kosongkan jika tidak ubah", fontSize = 10.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Switch(
                                        checked = editActive,
                                        onCheckedChange = { editActive = it }
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (editActive) "Akun Aktif" else "Akun Dinonaktifkan",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                TextButton(
                                    onClick = {
                                        val pin = (1000..9999).random()
                                        editPassword = "${selectedRole.code}$pin"
                                    }
                                ) {
                                    Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Generate Sandi", fontSize = 11.sp)
                                }
                            }

                            Button(
                                onClick = {
                                    onUpdateManagedUser(
                                        user.id,
                                        selectedRole,
                                        editTitle,
                                        editUsername,
                                        editPassword,
                                        editActive
                                    )
                                    editPassword = ""
                                    editingUserId = null
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("save_managed_user_${user.id}"),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Simpan Role", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RbacRoleMatrixInspectorTab(
    currentUser: UserProfile,
    onSimulateRole: (UserRole) -> Unit,
    headerContent: (@Composable () -> Unit)? = null
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("rbac_role_matrix_tab"),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (headerContent != null) {
            item {
                headerContent()
            }
        }
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFF6B21A8).copy(alpha = 0.12f)
                ),
                border = BorderStroke(1.5.dp, Color(0xFF6B21A8).copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("superadmin_authority_audit_summary_card")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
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
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = null,
                                tint = Color(0xFF6B21A8),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Audit Kewenangan Super Admin",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = EmeraldPrimary.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "17/17 Modul",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = EmeraldPrimary,
                                softWrap = false,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "• Eksklusif Super Admin: \"Akses Penuh\"",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 15.sp
                    )
                }
            }
        }

        items(UserRole.entries, key = { it.code }) { role ->
            val color = roleColorFor(role)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rbac_matrix_card_${role.code}"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(color.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = roleIconFor(role),
                                    contentDescription = null,
                                    tint = color,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = role.title,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp,
                                    color = color
                                )
                                Text(
                                    text = "Kode Role: ${role.name}",
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (role != currentUser.role) {
                            OutlinedButton(
                                onClick = { onSimulateRole(role) },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("simulate_role_btn_${role.code}")
                            ) {
                                Icon(Icons.Default.SwitchAccount, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Uji Role", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (role.description.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = role.description,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Menu Utama: ${role.bottomBarMenuLabels.joinToString(" • ")}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary
                    )
                    Text(
                        text = "Lainnya (${role.additionalMenuLabels.size}): ${role.additionalMenuLabels.joinToString(", ")}",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Permission Flags Row
                    val activePermissions = buildList {
                        if (role.canManageUserCredentials) add("Otoritas Eksklusif")
                        if (role.canManageSystem) add("Konfigurasi Sistem")
                        if (role.canManageStudents) add("Data Santri")
                        if (role.canManageMadinCurriculum) add("Kurikulum")
                        if (role.canManageHafalan) add("Input Tahfidz")
                        if (role.canManageAttendance) add("Input Presensi")
                        if (role.canManageFinance) add("Kelola Keuangan")
                        if (role.canApproveLeaves) add("Setujui Perizinan")
                        if (role.canAccessQrisDana) add("QRIS & Bayar DANA")
                        if (role.canAccessAuditLog) add("Audit Log")
                        if (role.canAccessBackup) add("Backup Database")
                        if (role.canViewReports) add("Laporan Eksekutif PDF")
                        if (role.isPersonalScopeOnly) add("Akses Data Pribadi")
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        activePermissions.forEach { perm ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = color.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = "✓ $perm",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = color,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun roleIconFor(role: UserRole): ImageVector = when (role) {
    UserRole.SUPER_ADMIN -> Icons.Default.AdminPanelSettings
    UserRole.ADMIN -> Icons.Default.ManageAccounts
    UserRole.TEACHER -> Icons.Default.School
    UserRole.TREASURER -> Icons.Default.AccountBalanceWallet
    UserRole.GUARDIAN -> Icons.Default.FamilyRestroom
    UserRole.STUDENT -> Icons.AutoMirrored.Filled.MenuBook
    UserRole.DIRECTOR -> Icons.Default.Mosque
    UserRole.STUDENT_OFFICER -> Icons.Default.AssignmentTurnedIn
}

private fun roleColorFor(role: UserRole): Color = role.roleColor
