package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.Invoice
import com.example.data.model.InvoiceStatus
import com.example.data.model.MonthlyFeeConfig
import com.example.data.model.SchoolInfaqOption
import com.example.data.model.Student
import com.example.data.repository.SimpRepository
import com.example.ui.theme.EmeraldPrimary
import java.util.UUID

@Composable
fun CreateInvoiceDialog(
    students: List<Student>,
    monthlyFeeConfig: MonthlyFeeConfig = MonthlyFeeConfig(),
    onDismiss: () -> Unit,
    onSave: (Invoice) -> Unit
) {
    var selectedStudent by remember(students) {
        mutableStateOf<Student?>(students.firstOrNull())
    }
    var title by remember { mutableStateOf("Syahriah") }
    val initialInfaq = (selectedStudent?.schoolInfaqAmount?.takeIf { it > 0L } ?: monthlyFeeConfig.infaqSekolah)
    var selectedSchoolInfaqOption by remember {
        mutableStateOf(SchoolInfaqOption.fromAmount(initialInfaq))
    }
    var customSchoolInfaqText by remember {
        mutableStateOf(
            if (SchoolInfaqOption.fromAmount(initialInfaq) == SchoolInfaqOption.LAINNYA) {
                initialInfaq.toString()
            } else {
                ""
            }
        )
    }
    val selectedSchoolInfaqAmount = selectedSchoolInfaqOption.amount
        ?: (customSchoolInfaqText.filter { it.isDigit() }.toLongOrNull() ?: 0L)
    var amountText by remember {
        mutableStateOf((monthlyFeeConfig.uangMakan + initialInfaq + monthlyFeeConfig.kasKamar).toString())
    }
    LaunchedEffect(selectedStudent?.id) {
        val stInfaq = selectedStudent?.schoolInfaqAmount?.takeIf { it > 0L } ?: monthlyFeeConfig.infaqSekolah
        val matchedOpt = SchoolInfaqOption.fromAmount(stInfaq)
        selectedSchoolInfaqOption = matchedOpt
        customSchoolInfaqText = if (matchedOpt == SchoolInfaqOption.LAINNYA) stInfaq.toString() else ""
        amountText = (monthlyFeeConfig.uangMakan + stInfaq + monthlyFeeConfig.kasKamar).toString()
    }
    var dueDate by remember { mutableStateOf(monthlyFeeConfig.dueDate.ifBlank { "10 Des 2026" }) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                Text(
                    text = "Penerbitan Tagihan Pesantren",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Pilih Penerima (${students.size} Santri):",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(students, key = { it.id }) { st ->
                        val isSelected = selectedStudent?.id == st.id
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedStudent = st },
                            label = {
                                Text(
                                    text = "${st.fullName} (${st.className})",
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldPrimary,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Deskripsi Tagihan") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Infak Operasional Sekolah (${SimpRepository.formatRupiah(selectedSchoolInfaqAmount)}):",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                SchoolInfaqOptionSelector(
                    selectedOption = selectedSchoolInfaqOption,
                    onOptionSelected = { opt ->
                        selectedSchoolInfaqOption = opt
                        val preset = opt.amount
                        if (preset != null) {
                            amountText = (monthlyFeeConfig.uangMakan + preset + monthlyFeeConfig.kasKamar).toString()
                        }
                    },
                    customAmountText = customSchoolInfaqText,
                    onCustomAmountChange = { digits ->
                        customSchoolInfaqText = digits
                        val parsed = digits.toLongOrNull() ?: 0L
                        amountText = (monthlyFeeConfig.uangMakan + parsed + monthlyFeeConfig.kasKamar).toString()
                    },
                    showInlineCustomInput = true,
                    accentColor = EmeraldPrimary,
                    tagPrefix = "create_invoice_school_infaq"
                )
                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { c -> c.isDigit() } },
                    label = { Text("Total Nominal Tagihan (Rp)") },
                    supportingText = {
                        Text(
                            "Makan ${SimpRepository.formatRupiah(monthlyFeeConfig.uangMakan)} + Infak ${SimpRepository.formatRupiah(selectedSchoolInfaqAmount)} + Kas Rp: ${SimpRepository.formatRupiah(monthlyFeeConfig.kasKamar).removePrefix("Rp ").trim()} / Minggu",
                            fontSize = 10.sp
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = dueDate,
                    onValueChange = { dueDate = it },
                    label = { Text("Jatuh Tempo") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(14.dp))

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
                        enabled = selectedStudent != null,
                        onClick = {
                            val target = selectedStudent ?: return@Button
                            val nominal = amountText.toLongOrNull()
                                ?: (monthlyFeeConfig.uangMakan + selectedSchoolInfaqAmount + monthlyFeeConfig.kasKamar)
                            onSave(
                                Invoice(
                                    id = "inv_" + UUID.randomUUID().toString().take(6),
                                    invoiceNumber = "INV-202611-" + (1000..9999).random(),
                                    studentId = target.id,
                                    studentName = target.fullName,
                                    guardianName = target.guardianName,
                                    title = title,
                                    category = "Syahriah Bulanan",
                                    amount = nominal,
                                    dueDate = dueDate,
                                    createdAt = SimpRepository.currentDateFormatted(),
                                    status = InvoiceStatus.BELUM_LUNAS,
                                    description = "Uang Makan ${SimpRepository.formatRupiah(monthlyFeeConfig.uangMakan)}, Infak Operasional Sekolah ${SimpRepository.formatRupiah(selectedSchoolInfaqAmount)} (${selectedSchoolInfaqOption.label}), Kas Kamar / Asrama Rp: ${SimpRepository.formatRupiah(monthlyFeeConfig.kasKamar).removePrefix("Rp ").trim()} / Minggu"
                                )
                            )
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Terbitkan")
                    }
                }
            }
        }
    }
}
