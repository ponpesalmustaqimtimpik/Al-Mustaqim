package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AttendanceRecord
import com.example.data.model.InstitutionSettings
import com.example.data.model.MadinAttendanceRecord
import com.example.data.model.MadinClass
import com.example.data.model.SchoolAttendanceRecord
import com.example.data.model.Student
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import java.util.Locale
import com.example.util.AttendanceClassRecapExporter
import com.example.util.AttendanceRecapExportResult
import com.example.util.PdfReportGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AttendanceClassRecapExportBar(
    selectedClassFilter: String,
    monthLabel: String,
    students: List<Student>,
    madinClasses: List<MadinClass>,
    attendanceRecords: List<AttendanceRecord>,
    madinAttendanceRecords: List<MadinAttendanceRecord>,
    schoolAttendanceRecords: List<SchoolAttendanceRecord>,
    institution: InstitutionSettings = InstitutionSettings(),
    officerName: String = "Pengurus Keamanan & Presensi",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var exportingFormat by remember { mutableStateOf<String?>(null) }
    var previewPdfResult by remember { mutableStateOf<AttendanceRecapExportResult?>(null) }
    var exportedCsvResult by remember { mutableStateOf<AttendanceRecapExportResult?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Unduh Rekapitulasi Bulanan Per Kelas",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Cakupan: $selectedClassFilter • $monthLabel",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = EmeraldContainer
            ) {
                Text(
                    text = "Siap Lapor",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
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
                onClick = {
                    if (exportingFormat != null) return@Button
                    exportingFormat = "PDF"
                    coroutineScope.launch {
                        val result = withContext(Dispatchers.IO) {
                            AttendanceClassRecapExporter.exportMonthlyClassAttendancePdf(
                                context = context,
                                monthLabel = monthLabel,
                                students = students,
                                madinClasses = madinClasses,
                                attendanceRecords = attendanceRecords,
                                madinAttendanceRecords = madinAttendanceRecords,
                                schoolAttendanceRecords = schoolAttendanceRecords,
                                selectedClassFilter = selectedClassFilter,
                                institution = institution,
                                officerName = officerName
                            )
                        }
                        exportingFormat = null
                        if (result != null) {
                            val savedAt = result.downloadDisplayPath ?: result.fileName
                            Toast.makeText(
                                context,
                                "PDF Rekap Absensi tersimpan di $savedAt",
                                Toast.LENGTH_LONG
                            ).show()
                            previewPdfResult = result
                        } else {
                            Toast.makeText(
                                context,
                                "Gagal membuat PDF rekapitulasi absensi.",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                },
                enabled = exportingFormat == null,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("class_monthly_export_pdf_btn")
            ) {
                if (exportingFormat == "PDF") {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.PictureAsPdf,
                        contentDescription = "Unduh Rekap Absensi Bulanan PDF",
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (exportingFormat == "PDF") "Membuat..." else "Unduh PDF",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }

            OutlinedButton(
                onClick = {
                    if (exportingFormat != null) return@OutlinedButton
                    exportingFormat = "CSV"
                    coroutineScope.launch {
                        val result = withContext(Dispatchers.IO) {
                            AttendanceClassRecapExporter.exportMonthlyClassAttendanceCsv(
                                context = context,
                                monthLabel = monthLabel,
                                students = students,
                                madinClasses = madinClasses,
                                attendanceRecords = attendanceRecords,
                                madinAttendanceRecords = madinAttendanceRecords,
                                schoolAttendanceRecords = schoolAttendanceRecords,
                                selectedClassFilter = selectedClassFilter,
                                institution = institution,
                                officerName = officerName
                            )
                        }
                        exportingFormat = null
                        if (result != null) {
                            val savedAt = result.downloadDisplayPath ?: result.fileName
                            Toast.makeText(
                                context,
                                "CSV Rekap Absensi tersimpan di $savedAt",
                                Toast.LENGTH_LONG
                            ).show()
                            exportedCsvResult = result
                        } else {
                            Toast.makeText(
                                context,
                                "Gagal membuat CSV rekapitulasi absensi.",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                },
                enabled = exportingFormat == null,
                border = BorderStroke(1.2.dp, GoldAccent),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("class_monthly_export_csv_btn")
            ) {
                if (exportingFormat == "CSV") {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color(0xFFB45309)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.TableChart,
                        contentDescription = "Unduh Rekap Absensi Bulanan CSV",
                        tint = Color(0xFFB45309),
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (exportingFormat == "CSV") "Membuat..." else "Unduh CSV",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFB45309),
                    maxLines = 1
                )
            }
        }
    }

    previewPdfResult?.let { result ->
        val shareMessage = buildString {
            appendLine("Assalamu'alaikum Wr. Wb.")
            appendLine()
            appendLine("Berikut *Laporan Rekapitulasi Absensi Bulanan Per Kelas* (${institution.institutionName}):")
            appendLine("• Periode: *${result.snapshot.monthLabel}*")
            appendLine("• Cakupan: *${result.snapshot.selectedClassScope}* (${result.snapshot.totalStudents} Santri)")
            appendLine("• Rata-rata Kehadiran: *${String.format(Locale.US, "%.1f%%", result.snapshot.overallAverageRate)}*")
        }
        InAppPdfViewerDialog(
            file = result.file,
            title = "Rekap Absensi ${result.snapshot.selectedClassScope}",
            subtitle = result.downloadDisplayPath ?: result.fileName,
            shareExtraText = shareMessage,
            onDismiss = { previewPdfResult = null }
        )
    }

    exportedCsvResult?.let { result ->
        val shareMessage = buildString {
            appendLine("Assalamu'alaikum Wr. Wb.")
            appendLine()
            appendLine("Berikut berkas *CSV Rekapitulasi Absensi Bulanan Per Kelas* (${institution.institutionName}):")
            appendLine("• Periode: *${result.snapshot.monthLabel}*")
            appendLine("• Cakupan: *${result.snapshot.selectedClassScope}* (${result.snapshot.totalStudents} Santri)")
            appendLine("• Rata-rata Kehadiran: *${String.format(Locale.US, "%.1f%%", result.snapshot.overallAverageRate)}*")
        }
        CsvExportSuccessDialog(
            result = result,
            onOpenCsv = {
                PdfReportGenerator.openFileWithMimeType(
                    context = context,
                    file = result.file,
                    mimeType = "text/csv",
                    title = "Buka Rekap Absensi CSV"
                )
            },
            onShareWhatsApp = {
                PdfReportGenerator.shareFileToWhatsApp(
                    context = context,
                    file = result.file,
                    mimeType = "text/csv",
                    title = "Kirim Rekap Absensi CSV",
                    extraText = shareMessage
                )
            },
            onShareSystem = {
                PdfReportGenerator.shareFileViaSystem(
                    context = context,
                    file = result.file,
                    mimeType = "text/csv",
                    title = "Bagikan Rekap Absensi CSV",
                    extraText = shareMessage
                )
            },
            onDismiss = { exportedCsvResult = null }
        )
    }
}

@Composable
private fun CsvExportSuccessDialog(
    result: AttendanceRecapExportResult,
    onOpenCsv: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onShareSystem: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("csv_export_success_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = "Ekspor CSV Berhasil",
                tint = EmeraldPrimary,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = "Laporan CSV Siap Dilaporkan",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Rekapitulasi absensi bulanan (${result.snapshot.selectedClassScope} • ${result.snapshot.totalStudents} santri) berhasil diekspor ke format CSV yang kompatibel dengan Excel & Google Sheets.",
                    style = MaterialTheme.typography.bodySmall
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = EmeraldContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = result.fileName,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldPrimary
                        )
                        Text(
                            text = "Lokasi: ${result.downloadDisplayPath ?: result.file.absolutePath}",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenCsv,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("csv_dialog_open_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = "Buka Berkas CSV",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Buka", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = onShareWhatsApp,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("csv_dialog_wa_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Kirim CSV ke WhatsApp",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("WhatsApp", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedButton(
                    onClick = onShareSystem,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("csv_dialog_share_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "Bagikan CSV ke Aplikasi Lain",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Bagikan ke Aplikasi Lain (Drive / Email)", fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Tutup", fontWeight = FontWeight.Bold)
            }
        }
    )
}
