package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.SimpRepository
import com.example.service.LiveGpsPoint
import com.example.service.LiveLocationTracker
import com.example.ui.theme.*
import java.util.Locale

/**
 * Kartu Visual Armada Bus Mudik
 */
@Composable
fun MudikFleetCard(
    fleet: MudikFleet,
    consulate: ConsulateRegion?,
    passengers: List<MudikPassenger>,
    onViewManifest: () -> Unit,
    onPrintManifest: () -> Unit,
    onChangeStatus: () -> Unit,
    onAddPassengerToBus: () -> Unit,
    onTrackGps: () -> Unit = {}
) {
    val context = LocalContext.current
    val occupancyPercent = fleet.calculateOccupancyPercentage(passengers.size)
    val percentInt = (occupancyPercent * 100).toInt()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("fleet_card_${fleet.id}"),
        colors = CardDefaults.cardColors(containerColor = SlateCardSurface),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, SlateBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            // Header: Nama Bus + Plat & Status Chip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = fleet.namaArmada,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "Plat: ${fleet.nomorPolisi} • Konsulat: ${consulate?.namaKonsulat ?: "Umum"}",
                        fontSize = 11.sp,
                        color = TextBlueGrey
                    )
                }

                // Status & Live GPS badges
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val (badgeBg, badgeText) = when (fleet.statusKeberangkatan) {
                        MudikFleetStatus.PERSIAPAN -> Color(0xFFF59E0B) to "Persiapan"
                        MudikFleetStatus.SIAP_BERANGKAT -> EmeraldPrimary to "Siap Berangkat"
                        MudikFleetStatus.PERJALANAN -> DanaBlue to "Dalam Perjalanan"
                        MudikFleetStatus.TIBA_DI_TUJUAN -> Color(0xFF6B7280) to "Tiba di Tujuan"
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(badgeBg.copy(alpha = 0.2f))
                            .clickable { onChangeStatus() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(text = badgeText, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = badgeBg)
                    }

                    if (fleet.isGpsLive) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(EmeraldPrimary.copy(alpha = 0.2f))
                                .clickable { onTrackGps() }
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "● GPS LIVE",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = EmeraldPrimary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Info Sopir & Rute
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0F172A), RoundedCornerShape(8.dp))
                    .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Person, contentDescription = null, tint = CyberOrangePrimary, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = "Sopir: ${fleet.namaSopir}", fontSize = 11.sp, color = TextBoneWhite)
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, tint = StatusError, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Tujuan: ${fleet.titikTurunAkhir}",
                            fontSize = 11.sp,
                            color = TextBoneWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Tombol Call/WhatsApp Sopir
                IconButton(
                    onClick = {
                        try {
                            val cleanNumber = fleet.kontakSopir.replace(Regex("[^0-9]"), "")
                            val formatted = if (cleanNumber.startsWith("0")) "62" + cleanNumber.substring(1) else cleanNumber
                            val uri = Uri.parse("https://api.whatsapp.com/send?phone=$formatted&text=Assalamu'alaikum%20Pak%20${Uri.encode(fleet.namaSopir)},%20koordinasi%20mudik%20pesantren%20Al-Mustaqim")
                            val intent = Intent(Intent.ACTION_VIEW, uri)
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            Toast.makeText(context, "Kontak Sopir: ${fleet.kontakSopir}", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Default.Phone, contentDescription = "Hubungi Sopir", tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Jadwal & Biaya
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "🗓 ${fleet.tanggalKeberangkatan}",
                    fontSize = 11.sp,
                    color = TextBlueGrey
                )
                Text(
                    text = SimpRepository.formatRupiah(fleet.estimasiBiayaPerSantri) + " / santri",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = CyberOrangePrimary
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Progress Bar Keterisian Kursi
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Keterisian: ${passengers.size} / ${fleet.kapasitasKursi} Kursi",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                    Text(
                        text = "$percentInt%",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (percentInt >= 100) StatusError else EmeraldPrimary
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { occupancyPercent },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = if (percentInt >= 100) StatusError else EmeraldPrimary,
                    trackColor = Color(0xFF334155)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onViewManifest,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f).height(36.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) {
                    Icon(Icons.AutoMirrored.Filled.List, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Manifest (${passengers.size})", fontSize = 11.sp)
                }

                Button(
                    onClick = onPrintManifest,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f).height(36.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = GoldDark)
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Cetak PDF", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                IconButton(
                    onClick = onTrackGps,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(DanaBlue.copy(alpha = 0.2f))
                        .testTag("btn_fleet_track_gps_${fleet.id}")
                ) {
                    Icon(Icons.Default.MyLocation, contentDescription = "Lacak GPS Armada", tint = DanaBlue, modifier = Modifier.size(18.dp))
                }

                IconButton(
                    onClick = onAddPassengerToBus,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(EmeraldPrimary.copy(alpha = 0.2f))
                ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = "Tambah Santri", tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
internal fun MudikLiveGpsTrackingSection(
    fleets: List<MudikFleet>,
    selectedFleet: MudikFleet?,
    activeTrackingFleetId: String?,
    liveGpsPoint: LiveGpsPoint?,
    canBroadcast: Boolean,
    onSelectFleet: (MudikFleet) -> Unit,
    onRequestStartGps: (String, String) -> Unit,
    onStopGps: (String) -> Unit,
    onUpdateCheckpoint: (String, String) -> Unit
) {
    val context = LocalContext.current
    var checkpointInput by remember(selectedFleet?.id) {
        mutableStateOf(selectedFleet?.currentCheckpoint ?: "")
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp)
            .testTag("mudik_live_gps_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp)
    ) {
        if (fleets.isNotEmpty()) {
            item {
                Text(
                    text = "Pilih Armada untuk Pantauan GPS Real-Time:",
                    fontSize = 11.sp,
                    color = TextBlueGrey
                )
                Spacer(modifier = Modifier.height(4.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(fleets, key = { it.id }) { flt ->
                        val isSelected = selectedFleet?.id == flt.id
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectFleet(flt) },
                            leadingIcon = if (flt.isGpsLive) {
                                {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(EmeraldPrimary)
                                    )
                                }
                            } else null,
                            label = {
                                Text(
                                    text = flt.namaArmada.take(22),
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldPrimary.copy(alpha = 0.22f),
                                selectedLabelColor = EmeraldPrimary
                            )
                        )
                    }
                }
            }
        }

        if (selectedFleet == null) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Belum ada armada mudik terdaftar.", color = TextBlueGrey, fontSize = 13.sp)
                }
            }
        } else {
            val isBroadcastingThisFleet = activeTrackingFleetId == selectedFleet.id
            val effectiveLat = if (isBroadcastingThisFleet && liveGpsPoint != null) liveGpsPoint.latitude else selectedFleet.currentLat
            val effectiveLng = if (isBroadcastingThisFleet && liveGpsPoint != null) liveGpsPoint.longitude else selectedFleet.currentLng
            val hasCoords = effectiveLat != null && effectiveLng != null && (effectiveLat != 0.0 || effectiveLng != 0.0)
            val effectiveSpeed = if (isBroadcastingThisFleet && liveGpsPoint != null) liveGpsPoint.speedKmh else selectedFleet.speedKmh
            val effectiveAccuracy = if (isBroadcastingThisFleet && liveGpsPoint != null) liveGpsPoint.accuracyMeters else selectedFleet.accuracyMeters
            val effectiveUpdatedAt = if (isBroadcastingThisFleet && liveGpsPoint != null) liveGpsPoint.timestampMillis else selectedFleet.gpsUpdatedAt
            val distanceFromPondokKm = if (hasCoords) {
                LiveLocationTracker.calculateDistanceKm(effectiveLat!!, effectiveLng!!)
            } else null

            // Canvas Route Radar Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = SlateCardSurface),
                    border = BorderStroke(1.dp, if (selectedFleet.isGpsLive) EmeraldPrimary else SlateBorder)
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
                                    text = selectedFleet.namaArmada,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "${selectedFleet.nomorPolisi} • Sopir: ${selectedFleet.namaSopir}",
                                    fontSize = 11.sp,
                                    color = TextBlueGrey
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (selectedFleet.isGpsLive) EmeraldPrimary.copy(alpha = 0.2f) else Color(0xFF334155)
                            ) {
                                Text(
                                    text = if (selectedFleet.isGpsLive) "● LIVE SYNC" else "OFFLINE",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (selectedFleet.isGpsLive) EmeraldPrimary else TextBlueGrey,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        // Adaptive Canvas Route Radar
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(130.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF09101D))
                                .border(1.dp, SlateBorder, RoundedCornerShape(12.dp))
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val start = Offset(x = size.width * 0.14f, y = size.height * 0.52f)
                                val end = Offset(x = size.width * 0.86f, y = size.height * 0.52f)

                                // Route baseline
                                drawLine(
                                    color = Color(0xFF334155),
                                    start = start,
                                    end = end,
                                    strokeWidth = 6f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                                )

                                // Origin marker (Pondok)
                                drawCircle(
                                    color = CyberOrangePrimary,
                                    radius = 12f,
                                    center = start
                                )

                                // Destination marker
                                drawCircle(
                                    color = DanaBlue,
                                    radius = 12f,
                                    center = end
                                )

                                // Bus live marker position derived from status + distance
                                val fraction = when (selectedFleet.statusKeberangkatan) {
                                    MudikFleetStatus.PERSIAPAN -> 0.04f
                                    MudikFleetStatus.SIAP_BERANGKAT -> 0.10f
                                    MudikFleetStatus.PERJALANAN -> {
                                        val km = distanceFromPondokKm ?: 25.0
                                        (0.18f + (km / 450.0).toFloat() * 0.65f).coerceIn(0.18f, 0.88f)
                                    }
                                    MudikFleetStatus.TIBA_DI_TUJUAN -> 1.0f
                                }
                                val busX = start.x + (end.x - start.x) * fraction
                                val busCenter = Offset(busX, start.y)

                                if (selectedFleet.isGpsLive || hasCoords) {
                                    drawLine(
                                        color = EmeraldPrimary,
                                        start = start,
                                        end = busCenter,
                                        strokeWidth = 7f
                                    )
                                    drawCircle(
                                        color = EmeraldPrimary.copy(alpha = 0.25f),
                                        radius = 28f,
                                        center = busCenter
                                    )
                                    drawCircle(
                                        color = EmeraldPrimary,
                                        radius = 16f,
                                        center = busCenter
                                    )
                                    drawCircle(
                                        color = Color.White,
                                        radius = 16f,
                                        center = busCenter,
                                        style = Stroke(width = 3f)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Column {
                                    Text("Asal Pondok", fontSize = 9.sp, color = CyberOrangePrimary, fontWeight = FontWeight.Bold)
                                    Text("Timpik", fontSize = 10.sp, color = Color.White)
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = selectedFleet.currentCheckpoint.ifBlank { selectedFleet.statusKeberangkatan.label },
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = LiveLocationTracker.formatRelativeUpdate(effectiveUpdatedAt),
                                        fontSize = 9.sp,
                                        color = TextBlueGrey
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Tujuan", fontSize = 9.sp, color = DanaBlue, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = selectedFleet.titikTurunAkhir.take(14),
                                        fontSize = 10.sp,
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        // Live Telemetry Grid
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GpsMetricBox(
                                label = "Koordinat",
                                value = if (hasCoords) String.format(Locale.US, "%.4f, %.4f", effectiveLat, effectiveLng) else "Menunggu GPS",
                                modifier = Modifier.weight(1.3f)
                            )
                            GpsMetricBox(
                                label = "Kecepatan",
                                value = String.format(Locale.US, "%.0f km/j", effectiveSpeed),
                                modifier = Modifier.weight(0.8f)
                            )
                            GpsMetricBox(
                                label = "Jarak Pondok",
                                value = if (distanceFromPondokKm != null) String.format(Locale.US, "%.1f km", distanceFromPondokKm) else "-",
                                modifier = Modifier.weight(0.9f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (effectiveAccuracy > 0f) "Akurasi ±${effectiveAccuracy.toInt()} m" else "Akurasi GPS perangkat",
                                fontSize = 10.sp,
                                color = TextBlueGrey
                            )
                            if (selectedFleet.trackedByUser.isNotBlank()) {
                                Text(
                                    text = "Penyiar: ${selectedFleet.trackedByUser}",
                                    fontSize = 10.sp,
                                    color = EmeraldPrimary
                                )
                            }
                        }

                        Button(
                            onClick = {
                                if (hasCoords) {
                                    val opened = LiveLocationTracker.openLocationInGoogleMaps(
                                        context = context,
                                        lat = effectiveLat!!,
                                        lng = effectiveLng!!,
                                        label = "${selectedFleet.namaArmada} (${selectedFleet.currentCheckpoint.ifBlank { selectedFleet.titikTurunAkhir }})"
                                    )
                                    if (!opened) {
                                        Toast.makeText(context, "Aplikasi Maps tidak ditemukan.", Toast.LENGTH_SHORT).show()
                                    }
                                } else {
                                    Toast.makeText(context, "Koordinat GPS armada belum disiarkan.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            enabled = hasCoords,
                            colors = ButtonDefaults.buttonColors(containerColor = DanaBlue),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("btn_open_gps_maps")
                        ) {
                            Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Buka Lokasi di Google Maps", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Broadcast & Checkpoint Controls for Staff/Coordinator/Guardian
            if (canBroadcast) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = SlateCardSurface),
                        border = BorderStroke(1.dp, SlateBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Kontrol Siaran Lokasi Perangkat (Koordinator Bus)",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "Gunakan HP pendamping bus untuk menyiarkan koordinat GPS nyata secara otomatis setiap 5 detik ke cloud Firestore.",
                                fontSize = 11.sp,
                                color = TextBlueGrey
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = checkpointInput,
                                    onValueChange = { checkpointInput = it },
                                    label = { Text("Pos Pantau / Rest Area", fontSize = 11.sp) },
                                    placeholder = { Text("Misal: Rest Area KM 379A", fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("input_gps_checkpoint"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = EmeraldPrimary,
                                        unfocusedBorderColor = SlateBorder,
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White
                                    )
                                )
                                FilledTonalButton(
                                    onClick = {
                                        if (checkpointInput.isNotBlank()) {
                                            onUpdateCheckpoint(selectedFleet.id, checkpointInput)
                                        }
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("btn_save_checkpoint")
                                ) {
                                    Text("Simpan Pos", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            Button(
                                onClick = {
                                    if (isBroadcastingThisFleet) {
                                        onStopGps(selectedFleet.id)
                                    } else {
                                        onRequestStartGps(selectedFleet.id, checkpointInput)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isBroadcastingThisFleet) StatusError else EmeraldPrimary
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("btn_toggle_gps_broadcast")
                            ) {
                                Icon(
                                    imageVector = if (isBroadcastingThisFleet) Icons.Default.StopCircle else Icons.Default.ShareLocation,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isBroadcastingThisFleet) {
                                        "Hentikan Siaran GPS Bus Ini"
                                    } else {
                                        "Mulai Siarkan GPS Bus Ini (Real-Time)"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GpsMetricBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = Color(0xFF0F172A)
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text(text = label, fontSize = 9.sp, color = TextBlueGrey)
            Text(
                text = value,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Kartu Baris Manifest Penumpang Santri dengan Sakelar Cepat Boarding
 */
@Composable
fun PassengerManifestItemCard(
    passenger: MudikPassenger,
    onToggleBoarding: () -> Unit,
    onTogglePayment: () -> Unit,
    onDelete: () -> Unit
) {
    val isBoarded = passenger.statusBoarding == MudikBoardingStatus.SUDAH_NAIK_BUS
    val isPaid = passenger.statusPembayaran == MudikPaymentStatus.LUNAS

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("passenger_item_${passenger.id}"),
        colors = CardDefaults.cardColors(containerColor = SlateCardSurface),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (isBoarded) EmeraldPrimary.copy(alpha = 0.6f) else SlateBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Seat Number Badge
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(if (isBoarded) EmeraldPrimary.copy(alpha = 0.2f) else Color(0xFF1E293B))
                    .border(1.dp, if (isBoarded) EmeraldPrimary else SlateBorder, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = passenger.nomorKursi.ifBlank { "—" },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isBoarded) EmeraldPrimary else TextBoneWhite
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            // Student Biodata & Trip Info
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = passenger.studentName,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${passenger.studentClass} • ${passenger.dormRoom}",
                    fontSize = 11.sp,
                    color = TextBlueGrey
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.PinDrop, contentDescription = null, tint = CyberOrangePrimary, modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "Turun: ${passenger.titikTurunPilihan}",
                        fontSize = 11.sp,
                        color = TextBoneWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Payment Status Chip (Klik untuk toggle)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (isPaid) EmeraldPrimary.copy(alpha = 0.2f) else StatusError.copy(alpha = 0.2f))
                            .clickable { onTogglePayment() }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (isPaid) "✓ Lunas" else "✕ Belum Lunas",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isPaid) EmeraldPrimary else StatusError
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Wali: ${passenger.guardianPhone}",
                        fontSize = 10.sp,
                        color = TextBlueGrey
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Big Boarding Check-in Button
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Button(
                    onClick = onToggleBoarding,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isBoarded) EmeraldPrimary else Color(0xFF334155)
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .height(38.dp)
                        .testTag("btn_boarding_${passenger.id}")
                ) {
                    Icon(
                        imageVector = if (isBoarded) Icons.Default.CheckCircle else Icons.Default.DirectionsBus,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = Color.White
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isBoarded) "Naik" else "Boarding",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(24.dp).padding(top = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Hapus Santri",
                        tint = TextBlueGrey,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}
