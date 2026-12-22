package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.Gender
import com.example.data.model.HafalanRecord
import com.example.data.model.Invoice
import com.example.data.model.InvoiceStatus
import com.example.data.model.Student
import com.example.data.repository.SimpRepository
import com.example.ui.MainNavigationTab
import com.example.ui.theme.DanaBlue
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary

@Composable
fun GlobalQuickSearchDialog(
    students: List<Student>,
    invoices: List<Invoice>,
    hafalanRecords: List<HafalanRecord>,
    allowedTabs: Set<MainNavigationTab> = MainNavigationTab.entries.toSet(),
    onDismiss: () -> Unit,
    onSelectStudent: (Student) -> Unit,
    onSelectInvoice: (Invoice) -> Unit,
    onNavigateToTab: (MainNavigationTab) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val dismissCleanly: () -> Unit = {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        onDismiss()
    }

    val matchingStudents = remember(query, students) {
        if (query.isBlank()) students.take(3)
        else students.filter {
            it.fullName.contains(query, ignoreCase = true) ||
                    it.nis.contains(query, ignoreCase = true) ||
                    it.roomName.contains(query, ignoreCase = true) ||
                    it.className.contains(query, ignoreCase = true)
        }
    }

    val matchingInvoices = remember(query, invoices) {
        if (query.isBlank()) invoices.take(2)
        else invoices.filter {
            it.invoiceNumber.contains(query, ignoreCase = true) ||
                    it.studentName.contains(query, ignoreCase = true) ||
                    it.title.contains(query, ignoreCase = true)
        }
    }

    val matchingHafalan = remember(query, hafalanRecords) {
        if (query.isBlank()) hafalanRecords.take(2)
        else hafalanRecords.filter {
            it.studentName.contains(query, ignoreCase = true) ||
                    it.surahName.contains(query, ignoreCase = true)
        }
    }

    val matchingTabs = remember(query, allowedTabs) {
        val visibleTabs = MainNavigationTab.entries.filter { it in allowedTabs }
        if (query.isBlank()) visibleTabs.take(4)
        else visibleTabs.filter {
            it.title.contains(query, ignoreCase = true)
        }
    }

    Dialog(
        onDismissRequest = dismissCleanly,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f)
                .imePadding()
                .testTag("global_quick_search_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ManageSearch,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Pencarian Cepat Global SIMP",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Cari Santri, NIS, Kamar, Tagihan, Surah, atau Fitur",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = dismissCleanly,
                        modifier = Modifier.testTag("close_global_search_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Ketik nama santri, NIS, nomor invoice, surah, atau menu...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = EmeraldPrimary) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Bersihkan")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("global_search_input")
                )

                Spacer(modifier = Modifier.height(12.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Section 1: Students
                    if (matchingStudents.isNotEmpty()) {
                        item {
                            Text(
                                text = "DATA SANTRI (${matchingStudents.size})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = EmeraldPrimary
                            )
                        }
                        items(matchingStudents) { student ->
                            val isPutra = student.gender == Gender.PUTRA
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        dismissCleanly()
                                        if (MainNavigationTab.STUDENTS in allowedTabs) {
                                            onNavigateToTab(MainNavigationTab.STUDENTS)
                                            onSelectStudent(student)
                                        } else {
                                            onNavigateToTab(MainNavigationTab.DASHBOARD)
                                        }
                                    }
                                    .testTag("global_search_student_${student.id}"),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(if (isPutra) EmeraldContainer else Color(0xFFF3E8FF)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Person,
                                                contentDescription = null,
                                                tint = if (isPutra) EmeraldPrimary else Color(0xFF7E22CE),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = student.fullName,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp
                                            )
                                            Text(
                                                text = "NIS: ${student.nis} • ${student.className} • ${student.roomName}",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (isPutra) EmeraldContainer else Color(0xFFF3E8FF)
                                    ) {
                                        Text(
                                            text = if (isPutra) "Putra" else "Putri",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isPutra) EmeraldPrimary else Color(0xFF7E22CE),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Section 2: Invoices
                    if (matchingInvoices.isNotEmpty()) {
                        item {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "TAGIHAN & INVOICE (${matchingInvoices.size})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = DanaBlue
                            )
                        }
                        items(matchingInvoices) { invoice ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onDismiss()
                                        val financeTarget = when {
                                            MainNavigationTab.FINANCE in allowedTabs -> MainNavigationTab.FINANCE
                                            MainNavigationTab.BILLING_PROOF in allowedTabs -> MainNavigationTab.BILLING_PROOF
                                            else -> MainNavigationTab.DASHBOARD
                                        }
                                        onNavigateToTab(financeTarget)
                                        if (invoice.status != InvoiceStatus.LUNAS) {
                                            onSelectInvoice(invoice)
                                        }
                                    },
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${invoice.invoiceNumber} • ${invoice.studentName}",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                        Text(
                                            text = invoice.title,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = SimpRepository.formatRupiah(invoice.amount),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 12.sp,
                                        color = DanaBlue
                                    )
                                }
                            }
                        }
                    }

                    // Section 3: Hafalan Records
                    if (matchingHafalan.isNotEmpty()) {
                        item {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "SETORAN TAHFIDZ (${matchingHafalan.size})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = EmeraldPrimary
                            )
                        }
                        items(matchingHafalan) { rec ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onDismiss()
                                        val eduTarget = if (MainNavigationTab.EDUCATION in allowedTabs) {
                                            MainNavigationTab.EDUCATION
                                        } else {
                                            MainNavigationTab.DASHBOARD
                                        }
                                        onNavigateToTab(eduTarget)
                                    },
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                        contentDescription = null,
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "${rec.studentName} • ${rec.surahName} (${rec.ayatStart}-${rec.ayatEnd})",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                        Text(
                                            text = "Juz ${rec.juzNumber} • Nilai: ${rec.kelancaran}",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Section 4: Modules
                    if (matchingTabs.isNotEmpty()) {
                        item {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "MODUL & FITUR SIMP (${matchingTabs.size})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        items(matchingTabs) { tab ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onDismiss()
                                        onNavigateToTab(tab)
                                    },
                                color = EmeraldContainer.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Buka Modul: ${tab.title}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = EmeraldPrimary
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
