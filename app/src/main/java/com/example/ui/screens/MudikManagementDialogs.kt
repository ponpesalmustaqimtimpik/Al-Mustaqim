package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.PersonAdd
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
import com.example.data.model.*
import com.example.ui.theme.*

@Composable
internal fun AddMudikFleetDialog(
    consulateRegions: List<ConsulateRegion>,
    onDismiss: () -> Unit,
    onSaveFleet: (MudikFleet) -> Unit
) {
    val context = LocalContext.current
    var busName by remember { mutableStateOf("") }
    var selectedConsulateForFleet by remember { mutableStateOf(consulateRegions.firstOrNull()?.id ?: "") }
    var capacityText by remember { mutableStateOf("50") }
    var driverName by remember { mutableStateOf("") }
    var driverPhone by remember { mutableStateOf("") }
    var policeNumber by remember { mutableStateOf("B 7123 KAA") }
    var dropLocation by remember { mutableStateOf("") }
    var departureTime by remember { mutableStateOf("12 April 2026, 08:00 WIB") }
    var feePerStudentText by remember { mutableStateOf("250000") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.DirectionsBus, contentDescription = null, tint = CyberOrangePrimary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Tambah Armada Bus Mudik", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextBoneWhite)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = busName,
                    onValueChange = { busName = it },
                    label = { Text("Nama Bus (e.g. Bus PO Haryanto 02)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_bus_name")
                )

                Text("Pilih Konsulat Daerah:", fontSize = 11.sp, color = TextBlueGrey)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(consulateRegions) { con ->
                        FilterChip(
                            selected = selectedConsulateForFleet == con.id,
                            onClick = { selectedConsulateForFleet = con.id },
                            label = { Text(con.namaKonsulat, fontSize = 10.sp) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = capacityText,
                        onValueChange = { capacityText = it },
                        label = { Text("Kapasitas Kursi") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = policeNumber,
                        onValueChange = { policeNumber = it },
                        label = { Text("No. Polisi") },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = driverName,
                        onValueChange = { driverName = it },
                        label = { Text("Nama Sopir") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = driverPhone,
                        onValueChange = { driverPhone = it },
                        label = { Text("No HP Sopir") },
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = dropLocation,
                    onValueChange = { dropLocation = it },
                    label = { Text("Titik Turun Akhir (e.g. Terminal Baranangsiang Bogor)") },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = departureTime,
                    onValueChange = { departureTime = it },
                    label = { Text("Jadwal Berangkat") },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = feePerStudentText,
                    onValueChange = { feePerStudentText = it },
                    label = { Text("Biaya Tiket per Santri (Rp)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (busName.isBlank() || dropLocation.isBlank()) {
                        Toast.makeText(context, "Nama bus dan titik turun wajib diisi!", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    val cap = capacityText.toIntOrNull() ?: 50
                    val fee = feePerStudentText.toLongOrNull() ?: 250_000L
                    val newFleet = MudikFleet(
                        id = "flt_${System.currentTimeMillis() % 100000}",
                        consulateId = selectedConsulateForFleet.ifBlank { consulateRegions.firstOrNull()?.id ?: "con_01" },
                        namaArmada = busName.trim(),
                        kapasitasKursi = cap,
                        namaSopir = driverName.ifBlank { "Pak Sopir" },
                        kontakSopir = driverPhone.ifBlank { "0812-0000-0000" },
                        titikKumpulKeberangkatan = "Lapangan Utama Ponpes Al-Mustaqim",
                        titikTurunAkhir = dropLocation.trim(),
                        tanggalKeberangkatan = departureTime.trim(),
                        estimasiBiayaPerSantri = fee,
                        statusKeberangkatan = MudikFleetStatus.PERSIAPAN,
                        nomorPolisi = policeNumber.trim()
                    )
                    onSaveFleet(newFleet)
                },
                colors = ButtonDefaults.buttonColors(containerColor = CyberOrangePrimary)
            ) {
                Text("Simpan Armada")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        },
        containerColor = SlateCardSurface
    )
}

@Composable
internal fun AddMudikPassengerDialog(
    students: List<Student>,
    mudikFleets: List<MudikFleet>,
    mudikPassengers: List<MudikPassenger>,
    initialFleetId: String?,
    onDismiss: () -> Unit,
    onAddPassenger: (MudikPassenger) -> Boolean
) {
    val context = LocalContext.current
    var selectedStudentForBus by remember { mutableStateOf<Student?>(students.firstOrNull()) }
    var targetFleetForPassenger by remember {
        mutableStateOf(mudikFleets.find { it.id == initialFleetId } ?: mudikFleets.firstOrNull())
    }
    var dropLocationSelected by remember { mutableStateOf("") }
    var seatNumber by remember { mutableStateOf("12A") }
    var baggageNotes by remember { mutableStateOf("1 Koper / Tas Besar") }
    var isPaymentLunas by remember { mutableStateOf(true) }

    LaunchedEffect(targetFleetForPassenger) {
        if (dropLocationSelected.isBlank() && targetFleetForPassenger != null) {
            dropLocationSelected = targetFleetForPassenger!!.titikTurunAkhir
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.PersonAdd, contentDescription = null, tint = EmeraldPrimary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Daftarkan Santri Mudik", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextBoneWhite)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Pilih Santri:", fontSize = 11.sp, color = TextBlueGrey)
                var expandedStudentSelect by remember { mutableStateOf(false) }
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { expandedStudentSelect = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = selectedStudentForBus?.let { "${it.fullName} (${it.className} - ${it.roomName})" } ?: "Pilih Santri...",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    DropdownMenu(
                        expanded = expandedStudentSelect,
                        onDismissRequest = { expandedStudentSelect = false }
                    ) {
                        students.forEach { st ->
                            DropdownMenuItem(
                                text = { Text("${st.fullName} (${st.nis})") },
                                onClick = {
                                    selectedStudentForBus = st
                                    expandedStudentSelect = false
                                }
                            )
                        }
                    }
                }

                Text("Pilih Armada Bus Mudik:", fontSize = 11.sp, color = TextBlueGrey)
                var expandedFleetSelect by remember { mutableStateOf(false) }
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { expandedFleetSelect = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val count = targetFleetForPassenger?.let { flt -> mudikPassengers.count { it.mudikFleetId == flt.id } } ?: 0
                        Text(
                            text = targetFleetForPassenger?.let { "${it.namaArmada} ($count/${it.kapasitasKursi} Kursi)" } ?: "Pilih Bus...",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    DropdownMenu(
                        expanded = expandedFleetSelect,
                        onDismissRequest = { expandedFleetSelect = false }
                    ) {
                        mudikFleets.forEach { flt ->
                            val count = mudikPassengers.count { it.mudikFleetId == flt.id }
                            DropdownMenuItem(
                                text = { Text("${flt.namaArmada} ($count/${flt.kapasitasKursi} Kursi)") },
                                onClick = {
                                    targetFleetForPassenger = flt
                                    dropLocationSelected = flt.titikTurunAkhir
                                    expandedFleetSelect = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = dropLocationSelected,
                    onValueChange = { dropLocationSelected = it },
                    label = { Text("Titik Turun Santri") },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = seatNumber,
                        onValueChange = { seatNumber = it },
                        label = { Text("Nomor Kursi") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = baggageNotes,
                        onValueChange = { baggageNotes = it },
                        label = { Text("Bawaan") },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = isPaymentLunas,
                        onCheckedChange = { isPaymentLunas = it }
                    )
                    Text(
                        text = "Tiket Sudah Lunas Dibayar",
                        fontSize = 12.sp,
                        color = if (isPaymentLunas) EmeraldPrimary else TextBlueGrey
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val st = selectedStudentForBus
                    val flt = targetFleetForPassenger
                    if (st == null || flt == null) {
                        Toast.makeText(context, "Pilih santri dan bus terlebih dahulu!", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    val newPassenger = MudikPassenger(
                        id = "psg_${System.currentTimeMillis() % 100000}",
                        mudikFleetId = flt.id,
                        studentId = st.id,
                        studentName = st.fullName,
                        studentClass = st.className,
                        dormRoom = st.roomName,
                        guardianPhone = st.guardianPhone,
                        titikTurunPilihan = dropLocationSelected.ifBlank { flt.titikTurunAkhir },
                        statusPembayaran = if (isPaymentLunas) MudikPaymentStatus.LUNAS else MudikPaymentStatus.BELUM_LUNAS,
                        statusBoarding = MudikBoardingStatus.BELUM,
                        nomorKursi = seatNumber.trim(),
                        catatanBarangBawaan = baggageNotes.trim()
                    )
                    val success = onAddPassenger(newPassenger)
                    if (success) {
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
            ) {
                Text("Daftarkan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        },
        containerColor = SlateCardSurface
    )
}

@Composable
internal fun AddConsulateRegionDialog(
    onDismiss: () -> Unit,
    onSaveConsulate: (ConsulateRegion) -> Unit
) {
    var conName by remember { mutableStateOf("") }
    var ketuaName by remember { mutableStateOf("") }
    var contactPhone by remember { mutableStateOf("") }
    var areaScope by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Tambah Konsulat Santri Baru", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextBoneWhite)
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = conName,
                    onValueChange = { conName = it },
                    label = { Text("Nama Konsulat (e.g. Konsulat Kalimantan)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = ketuaName,
                    onValueChange = { ketuaName = it },
                    label = { Text("Nama Ketua Konsulat Santri") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = contactPhone,
                    onValueChange = { contactPhone = it },
                    label = { Text("No. Kontak Koordinator") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = areaScope,
                    onValueChange = { areaScope = it },
                    label = { Text("Wilayah Cakupan (Kabupaten/Kota)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (conName.isBlank()) return@Button
                    val newCon = ConsulateRegion(
                        id = "con_${System.currentTimeMillis() % 100000}",
                        namaKonsulat = conName.trim(),
                        ketuaKonsulatSantri = ketuaName.ifBlank { "Pengurus Santri" },
                        nomorKontakKoordinator = contactPhone.ifBlank { "0812-0000-0000" },
                        wilayahCakupan = areaScope.trim()
                    )
                    onSaveConsulate(newCon)
                },
                colors = ButtonDefaults.buttonColors(containerColor = CyberOrangePrimary)
            ) {
                Text("Simpan Konsulat")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        },
        containerColor = SlateCardSurface
    )
}

@Composable
internal fun UpdateMudikFleetStatusDialog(
    fleet: MudikFleet,
    onDismiss: () -> Unit,
    onSelectStatus: (MudikFleetStatus) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Update Status Armada Bus", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextBoneWhite)
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Armada: ${fleet.namaArmada}", fontSize = 12.sp, color = TextBlueGrey)
                MudikFleetStatus.entries.forEach { status ->
                    val isSelected = fleet.statusKeberangkatan == status
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) CyberOrangePrimary.copy(alpha = 0.2f) else Color.Transparent)
                            .clickable { onSelectStatus(status) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = { onSelectStatus(status) }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(status.label, color = if (isSelected) CyberOrangePrimary else Color.White, fontSize = 13.sp)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup")
            }
        },
        containerColor = SlateCardSurface
    )
}
