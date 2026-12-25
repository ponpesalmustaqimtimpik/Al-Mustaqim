package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.Gender
import com.example.data.model.Student
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.ui.theme.*

/**
 * Dialog Khusus SUPER_ADMIN untuk menentukan, membuatkan, mengedit, dan mereset
 * masing-masing Username & Password untuk Role SANTRI (STUDENT) dan WALI SANTRI (GUARDIAN).
 */
@Composable
fun SuperAdminCredentialManagerDialog(
    students: List<Student>,
    currentUser: UserProfile,
    onSaveCredentials: (
        studentId: String,
        studentUsername: String,
        studentPassword: String,
        guardianUsername: String,
        guardianPassword: String
    ) -> Unit,
    onGenerateCredentials: (studentId: String, useRandomPin: Boolean) -> Unit = { _, _ -> },
    onResetCredentialsToDefault: (studentId: String) -> Unit = {},
    onBatchGenerateOrResetAll: (useRandomPin: Boolean) -> Unit = {},
    onOpenFullManagementScreen: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var editingStudentId by remember { mutableStateOf<String?>(students.firstOrNull()?.id) }

    val filteredStudents = remember(students, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            students
        } else {
            students.filter { st ->
                st.fullName.contains(q, ignoreCase = true) ||
                        st.nis.contains(q, ignoreCase = true) ||
                        st.guardianName.contains(q, ignoreCase = true) ||
                        st.effectiveStudentUsername.contains(q, ignoreCase = true) ||
                        st.effectiveGuardianUsername.contains(q, ignoreCase = true)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.92f)
                .testTag("super_admin_credential_manager_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp)
            ) {
                // Header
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
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(GenZPurple),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AdminPanelSettings,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Manajemen Akun Santri & Wali",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = GenZPurple.copy(alpha = 0.2f)
                                ) {
                                    Text(
                                        text = "SUPER_ADMIN",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = GenZPurple,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Kelola akun & sandi Santri serta Wali Santri",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_credential_manager_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup")
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Policy Banner
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = EmeraldContainer.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Dikelola Super Admin (${currentUser.name}) • Langsung aktif saat disimpan.",
                            fontSize = 11.sp,
                            color = OnEmeraldContainer,
                            lineHeight = 15.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Quick Batch Actions & Full Screen Hub Shortcut
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { onBatchGenerateOrResetAll(true) },
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .testTag("dialog_batch_generate_button"),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = GenZPurple.copy(alpha = 0.2f),
                            contentColor = GenZPurple
                        )
                    ) {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Generate Semua", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = { onBatchGenerateOrResetAll(false) },
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .testTag("dialog_batch_reset_button"),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset Default Semua", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Search bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Cari nama santri, NIS, nama wali, atau username...", fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = EmeraldPrimary) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Hapus pencarian")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("credential_manager_search_input")
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Student & Guardian Credentials List
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("credential_manager_student_list"),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredStudents, key = { it.id }) { student ->
                        val isExpanded = editingStudentId == student.id
                        StudentGuardianCredentialEditorItem(
                            student = student,
                            isExpanded = isExpanded,
                            canEdit = currentUser.role.canManageUserCredentials,
                            onToggleExpand = {
                                editingStudentId = if (isExpanded) null else student.id
                            },
                            onQuickGenerate = {
                                onGenerateCredentials(student.id, true)
                            },
                            onQuickReset = {
                                onResetCredentialsToDefault(student.id)
                            },
                            onSave = { stUser, stPass, grdUser, grdPass ->
                                onSaveCredentials(student.id, stUser, stPass, grdUser, grdPass)
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onOpenFullManagementScreen != null) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenFullManagementScreen()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("open_full_role_hub_from_dialog"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFF6B21A8)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF6B21A8))
                        ) {
                            Icon(Icons.Default.ManageAccounts, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Kelola Role & Staf", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }

                    Button(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("done_credential_manager_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Selesai", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun StudentGuardianCredentialEditorItem(
    student: Student,
    isExpanded: Boolean,
    canEdit: Boolean,
    onToggleExpand: () -> Unit,
    onQuickGenerate: () -> Unit = {},
    onQuickReset: () -> Unit = {},
    onSave: (studentUsername: String, studentPassword: String, guardianUsername: String, guardianPassword: String) -> Unit
) {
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
    var savedBannerVisible by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("credential_card_${student.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (isExpanded) 1.5.dp else 1.dp,
            color = if (isExpanded) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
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
                        modifier = Modifier.size(38.dp)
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
                            text = "NIS: ${student.nis} • Wali: ${student.guardianName}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                FilledTonalButton(
                    onClick = onToggleExpand,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("toggle_edit_cred_${student.id}")
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.Key,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isExpanded) "Tutup" else "Atur User & Sandi",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Quick credential badges summary
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    color = EmeraldContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.3f))
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text(
                            text = "🎓 AKUN SANTRI (STUDENT)",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = EmeraldPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "User: ${student.effectiveStudentUsername}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = if (student.isStudentPasswordConfigured) {
                                "Sandi: •••••••• (terenkripsi)"
                            } else {
                                "Sandi: Belum diatur"
                            },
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
                    border = BorderStroke(1.dp, GoldDark.copy(alpha = 0.3f))
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text(
                            text = "👪 AKUN WALI SANTRI (GUARDIAN)",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = GoldDark
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "User: ${student.effectiveGuardianUsername}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = if (student.isGuardianPasswordConfigured) {
                                "Sandi: •••••••• (terenkripsi)"
                            } else {
                                "Sandi: Belum diatur"
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            if (isExpanded && canEdit) {
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "1. Tetapkan User & Password Role SANTRI (${student.fullName})",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = EmeraldPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = stUsername,
                        onValueChange = {
                            stUsername = it
                            savedBannerVisible = false
                        },
                        label = { Text("Username Santri", fontSize = 11.sp) },
                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_st_username_${student.id}"),
                        shape = RoundedCornerShape(10.dp)
                    )
                    OutlinedTextField(
                        value = stPassword,
                        onValueChange = {
                            stPassword = it
                            savedBannerVisible = false
                        },
                        label = { Text("Sandi Baru Santri", fontSize = 11.sp) },
                        placeholder = { Text("Kosongkan = tetap", fontSize = 10.sp) },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_st_password_${student.id}"),
                        shape = RoundedCornerShape(10.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "2. Tetapkan User & Password Role WALI SANTRI (${student.guardianName})",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = GoldDark
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = grdUsername,
                        onValueChange = {
                            grdUsername = it
                            savedBannerVisible = false
                        },
                        label = { Text("Username Wali", fontSize = 11.sp) },
                        leadingIcon = { Icon(Icons.Default.SupervisorAccount, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_grd_username_${student.id}"),
                        shape = RoundedCornerShape(10.dp)
                    )
                    OutlinedTextField(
                        value = grdPassword,
                        onValueChange = {
                            grdPassword = it
                            savedBannerVisible = false
                        },
                        label = { Text("Sandi Baru Wali", fontSize = 11.sp) },
                        placeholder = { Text("Kosongkan = tetap", fontSize = 10.sp) },
                        leadingIcon = { Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_grd_password_${student.id}"),
                        shape = RoundedCornerShape(10.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            stPassword = ""
                            grdPassword = ""
                            onQuickReset()
                            savedBannerVisible = true
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("reset_default_cred_${student.id}")
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset Sandi", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }

                    OutlinedButton(
                        onClick = {
                            stPassword = ""
                            grdPassword = ""
                            onQuickGenerate()
                            savedBannerVisible = true
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("auto_generate_cred_${student.id}")
                    ) {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Generate PIN", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }

                    Button(
                        onClick = {
                            onSave(stUsername, stPassword, grdUsername, grdPassword)
                            stPassword = ""
                            grdPassword = ""
                            savedBannerVisible = true
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_cred_${student.id}")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Simpan", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (savedBannerVisible) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "✅ User & Password berhasil disimpan oleh Super Admin dan siap digunakan untuk Login!",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = StatusSuccess
                    )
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

/**
 * Kartu Informasi & Pengelolaan Akun Login Santri & Wali Santri
 * yang dapat ditampilkan di dalam StudentProfileDialog maupun Dashboard Santri / Wali Santri.
 */
@Composable
fun StudentGuardianCredentialSectionCard(
    student: Student,
    currentUser: UserProfile,
    onSaveCredentials: (
        studentUsername: String,
        studentPassword: String,
        guardianUsername: String,
        guardianPassword: String
    ) -> Unit = { _, _, _, _ -> }
) {
    val isSuperAdmin = currentUser.role.canManageUserCredentials
    val isLinkedGuardian = currentUser.role == UserRole.GUARDIAN && currentUser.linkedStudentId == student.id
    val isLinkedStudent = currentUser.role == UserRole.STUDENT && currentUser.linkedStudentId == student.id

    var isEditing by remember { mutableStateOf(false) }
    var stUsername by remember(student.id, student.studentUsername, student.credentialsUpdatedAt) { mutableStateOf(student.effectiveStudentUsername) }
    var stPassword by remember(student.id, student.credentialsUpdatedAt) { mutableStateOf("") }
    var grdUsername by remember(student.id, student.guardianUsername, student.credentialsUpdatedAt) { mutableStateOf(student.effectiveGuardianUsername) }
    var grdPassword by remember(student.id, student.credentialsUpdatedAt) { mutableStateOf("") }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("student_guardian_credential_section_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, if (isSuperAdmin) Color(0xFF6B21A8).copy(alpha = 0.5f) else EmeraldPrimary.copy(alpha = 0.4f))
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
                    Icon(
                        imageVector = Icons.Default.AdminPanelSettings,
                        contentDescription = null,
                        tint = if (isSuperAdmin) Color(0xFF6B21A8) else EmeraldPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Akun Login Santri & Wali Santri",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "User & Password ditentukan / dibuatkan oleh SUPER_ADMIN",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (isSuperAdmin) {
                    FilledTonalButton(
                        onClick = { isEditing = !isEditing },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .height(32.dp)
                            .testTag("profile_edit_credentials_button")
                    ) {
                        Icon(
                            imageVector = if (isEditing) Icons.Default.Close else Icons.Default.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isEditing) "Batal" else "Ubah User/Sandi",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Santri Credential Box
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    color = EmeraldContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.3f))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "🎓 ROLE: SANTRI",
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

                // Guardian Credential Box
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    color = GoldContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, GoldDark.copy(alpha = 0.3f))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "👪 ROLE: WALI SANTRI",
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

            if (isEditing && isSuperAdmin) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Form Otoritas Super Admin — Buat / Ubah Kredensial:",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF6B21A8)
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

                Spacer(modifier = Modifier.height(6.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = grdUsername,
                        onValueChange = { grdUsername = it },
                        label = { Text("User Wali Santri", fontSize = 11.sp) },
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

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val slug = student.defaultCredentialSlug
                            val pin = (1000..9999).random()
                            stUsername = "santri.$slug"
                            stPassword = "${slug}$pin"
                            grdUsername = "wali.$slug"
                            grdPassword = "wali$pin"
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Generate PIN", fontSize = 11.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            val slug = student.defaultCredentialSlug
                            stUsername = "santri.$slug"
                            stPassword = "Niswa${(1000..9999).random()}"
                            grdUsername = "wali.$slug"
                            grdPassword = "Wali${(1000..9999).random()}"
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Sandi Sementara", fontSize = 11.sp)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Button(
                    onClick = {
                        onSaveCredentials(stUsername, stPassword, grdUsername, grdPassword)
                        stPassword = ""
                        grdPassword = ""
                        isEditing = false
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_save_credentials_button"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Simpan User & Password (Super Admin)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (isSuperAdmin) {
                    "Otoritas aktif: Anda login sebagai SUPER_ADMIN dan dapat menentukan User & Password Santri maupun Wali Santri."
                } else {
                    "Ketentuan Keamanan: User & Password akun Santri dan Wali Santri ditetapkan oleh ${student.credentialsCreatedBy}."
                },
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
