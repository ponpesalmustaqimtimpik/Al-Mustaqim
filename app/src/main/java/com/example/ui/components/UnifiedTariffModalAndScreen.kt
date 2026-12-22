package com.example.ui.components

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.entity.MonthlyFeeTariffEntity
import com.example.data.model.MonthlyFeeConfig
import com.example.data.model.Student
import com.example.data.model.UserProfile
import com.example.data.repository.SimpRepository
import com.example.ui.theme.EmeraldPrimary

/**
 * Dialog terpadu untuk konfigurasi tarif bulanan & penerbitan tagihan massal.
 * Menggantikan `MonthlyFeeConfigurationDialog`.
 */
@Composable
fun UnifiedTariffDialog(
    initialConfig: MonthlyFeeConfig,
    activeStudents: List<Student>,
    treasurerName: String,
    onDismiss: () -> Unit,
    onSaveConfigOnly: (MonthlyFeeConfig) -> Unit,
    onGenerateBatchInvoices: (MonthlyFeeConfig, String) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f)
                .testTag("monthly_fee_config_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = EmeraldPrimary.copy(alpha = 0.15f),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Tune, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(22.dp))
                            }
                        }
                        Column {
                            Text("Penetapan Tarif Bulanan Pesantren", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text("Atur rincian & terbitkan tagihan massal", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_fee_config_dialog")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup")
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    UnifiedTariffAndBatchBillingContent(
                        initialConfig = initialConfig,
                        activeStudents = activeStudents,
                        treasurerName = treasurerName,
                        primarySaveLabel = "Simpan Tarif",
                        onSaveConfig = { cfg ->
                            onSaveConfigOnly(cfg)
                            onDismiss()
                        },
                        onGenerateBatchInvoices = onGenerateBatchInvoices
                    )
                }
            }
        }
    }
}

/**
 * Layar penuh konfigurasi tarif syahriyah (Room Database + BRI).
 * Menggantikan `MonthlyFeeTariffAdminScreen`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnifiedTariffAdminScreen(
    currentUser: UserProfile,
    currentConfig: MonthlyFeeConfig,
    activeStudents: List<Student>,
    onBack: () -> Unit,
    onSaveTariffToRoom: (MonthlyFeeTariffEntity) -> Unit,
    onGenerateBatchInvoices: (MonthlyFeeConfig, String) -> Unit
) {
    val context = LocalContext.current
    BackHandler { onBack() }

    Scaffold(
        modifier = Modifier
            .systemBarsPadding()
            .testTag("monthly_fee_tariff_admin_screen")
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("admin_tariff_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Kelola Syahriah Bulanan", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Konfigurasi Tarif Syahriah Bulanan", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            UnifiedTariffAndBatchBillingContent(
                initialConfig = currentConfig,
                activeStudents = activeStudents,
                treasurerName = currentUser.name,
                primarySaveLabel = "Simpan ke Room",
                onSaveConfig = { cfg ->
                    val entity = MonthlyFeeTariffEntity(
                        id = 1,
                        uangMakan = cfg.uangMakan,
                        infaqSekolah = cfg.infaqSekolah,
                        kasKamar = cfg.kasKamar,
                        effectiveMonth = cfg.targetMonth,
                        effectiveYear = cfg.targetYear,
                        dueDate = cfg.dueDate,
                        updatedBy = currentUser.name,
                        updatedAt = System.currentTimeMillis()
                    )
                    onSaveTariffToRoom(entity)
                    val total = cfg.uangMakan + cfg.infaqSekolah + cfg.kasKamar
                    Toast.makeText(
                        context,
                        "Tarif tersimpan permanen di Room: ${SimpRepository.formatRupiah(total)}/santri",
                        Toast.LENGTH_LONG
                    ).show()
                },
                onGenerateBatchInvoices = { cfg, targetClass ->
                    onGenerateBatchInvoices(cfg, targetClass)
                    Toast.makeText(context, "Tagihan massal berhasil diterbitkan!", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }
}
