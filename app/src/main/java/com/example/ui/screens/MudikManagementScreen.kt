package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.filled.*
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
import com.example.util.PdfReportGenerator
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MudikManagementScreen(
    currentUser: UserProfile,
    consulateRegions: List<ConsulateRegion>,
    mudikFleets: List<MudikFleet>,
    mudikPassengers: List<MudikPassenger>,
    students: List<Student>,
    institution: InstitutionSettings = InstitutionSettings(),
    activeTrackingFleetId: String? = null,
    liveGpsPoint: LiveGpsPoint? = null,
    onStartFleetGps: (String, String) -> Unit = { _, _ -> },
    onStopFleetGps: (String) -> Unit = {},
    onUpdateFleetCheckpoint: (String, String) -> Unit = { _, _ -> },
    onAddConsulate: (ConsulateRegion) -> Unit = {},
    onAddFleet: (MudikFleet) -> Unit = {},
    onUpdateFleetStatus: (String, MudikFleetStatus) -> Unit = { _, _ -> },
    onAddPassenger: (MudikPassenger) -> Boolean = { false },
    onDeletePassenger: (String) -> Unit = {},
    onToggleBoarding: (String) -> Unit = {},
    onTogglePayment: (String) -> Unit = {},
    onNavigateBack: () -> Unit = {}
) {
    val context = LocalContext.current
    var activeTab by remember { mutableIntStateOf(0) } // 0: Daftar Armada, 1: Manifest Penumpang, 2: Live GPS
    val liveFleetCount = remember(mudikFleets) { mudikFleets.count { it.isGpsLive } }

    // Filter state
    var selectedConsulateId by remember { mutableStateOf("ALL") }
    var selectedFleetIdForManifest by remember { mutableStateOf<String?>(mudikFleets.firstOrNull()?.id) }
    var searchQuery by remember { mutableStateOf("") }
    var boardingFilter by remember { mutableStateOf<MudikBoardingStatus?>(null) } // null = Semua

    // Dialog state
    var showAddFleetDialog by remember { mutableStateOf(false) }
    var showAddPassengerDialog by remember { mutableStateOf(false) }
    var showAddConsulateDialog by remember { mutableStateOf(false) }
    var fleetForStatusUpdate by remember { mutableStateOf<MudikFleet?>(null) }

    // Pending GPS broadcast target after permission request
    var pendingGpsFleetId by remember { mutableStateOf<String?>(null) }
    var pendingGpsCheckpoint by remember { mutableStateOf("") }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        val targetId = pendingGpsFleetId
        if (granted && !targetId.isNullOrBlank()) {
            onStartFleetGps(targetId, pendingGpsCheckpoint)
            Toast.makeText(context, "Siaran GPS Live armada dimulai!", Toast.LENGTH_SHORT).show()
        } else if (!granted) {
            Toast.makeText(
                context,
                "Izin lokasi GPS ditolak. Aktifkan izin lokasi untuk menyiarkan posisi bus.",
                Toast.LENGTH_LONG
            ).show()
        }
        pendingGpsFleetId = null
    }

    // Synchronize fleet selection if null
    LaunchedEffect(mudikFleets) {
        if (selectedFleetIdForManifest == null && mudikFleets.isNotEmpty()) {
            selectedFleetIdForManifest = mudikFleets.first().id
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Compact Inline Header (tanpa duplikasi TopAppBar)
            Surface(
                color = DarkBackground,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("mudik_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali",
                            tint = Color.White
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Manajemen Mudik & Konsulat",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Rombongan Mudik Liburan • Armada Bus & Boarding",
                            fontSize = 11.sp,
                            color = TextBlueGrey
                        )
                    }
                    IconButton(
                        onClick = { showAddFleetDialog = true },
                        modifier = Modifier.testTag("add_fleet_top_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DirectionsBus,
                            contentDescription = "Tambah Bus",
                            tint = CyberOrangePrimary
                        )
                    }
                    IconButton(
                        onClick = { showAddPassengerDialog = true },
                        modifier = Modifier.testTag("add_passenger_top_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PersonAdd,
                            contentDescription = "Daftar Santri Mudik",
                            tint = EmeraldPrimary
                        )
                    }
                }
            }

            // === TAB SELEKTOR TRIPLE (ARMADA, MANIFEST, LIVE GPS) ===
            ScrollableTabRow(
                selectedTabIndex = activeTab,
                containerColor = Color(0xFF1E293B),
                contentColor = CyberOrangePrimary,
                edgePadding = 8.dp,
                indicator = {}
            ) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    modifier = Modifier.testTag("tab_mudik_fleets"),
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.DirectionsBus,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (activeTab == 0) CyberOrangePrimary else TextBlueGrey
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Armada (${mudikFleets.size})",
                                fontWeight = if (activeTab == 0) FontWeight.Bold else FontWeight.Normal,
                                color = if (activeTab == 0) CyberOrangePrimary else TextBlueGrey
                            )
                        }
                    }
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    modifier = Modifier.testTag("tab_mudik_passengers"),
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.FormatListNumbered,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (activeTab == 1) CyberOrangePrimary else TextBlueGrey
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Manifest (${mudikPassengers.size})",
                                fontWeight = if (activeTab == 1) FontWeight.Bold else FontWeight.Normal,
                                color = if (activeTab == 1) CyberOrangePrimary else TextBlueGrey
                            )
                        }
                    }
                )
                Tab(
                    selected = activeTab == 2,
                    onClick = { activeTab = 2 },
                    modifier = Modifier.testTag("tab_mudik_gps"),
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.MyLocation,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (activeTab == 2) EmeraldPrimary else TextBlueGrey
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Live GPS ($liveFleetCount)",
                                fontWeight = if (activeTab == 2) FontWeight.Bold else FontWeight.Normal,
                                color = if (activeTab == 2) EmeraldPrimary else TextBlueGrey
                            )
                        }
                    }
                )
            }

            // === REKAPITULASI RINGKAS ATAS ===
            val totalCapacity = mudikFleets.sumOf { it.kapasitasKursi }
            val totalBooked = mudikPassengers.size
            val totalBoarded = mudikPassengers.count { it.statusBoarding == MudikBoardingStatus.SUDAH_NAIK_BUS }
            val totalPaid = mudikPassengers.count { it.statusPembayaran == MudikPaymentStatus.LUNAS }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                colors = CardDefaults.cardColors(containerColor = SlateCardSurface),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, SlateBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = "$totalBooked / $totalCapacity", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = CyberOrangePrimary)
                        Text(text = "Kursi Terisi", fontSize = 10.sp, color = TextBlueGrey)
                    }
                    VerticalDivider(modifier = Modifier.height(28.dp), thickness = 1.dp, color = SlateBorder)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = "$totalBoarded Santri", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                        Text(text = "Sudah Boarding", fontSize = 10.sp, color = TextBlueGrey)
                    }
                    VerticalDivider(modifier = Modifier.height(28.dp), thickness = 1.dp, color = SlateBorder)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = "$totalPaid Santri", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = DanaBlue)
                        Text(text = "Tiket Lunas", fontSize = 10.sp, color = TextBlueGrey)
                    }
                }
            }

            // === FILTER KONSULAT KEDAERAHAN ===
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    FilterChip(
                        selected = selectedConsulateId == "ALL",
                        onClick = { selectedConsulateId = "ALL" },
                        label = { Text("Semua Konsulat", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyberOrangePrimary.copy(alpha = 0.2f),
                            selectedLabelColor = CyberOrangePrimary
                        )
                    )
                }
                items(consulateRegions) { consulate ->
                    FilterChip(
                        selected = selectedConsulateId == consulate.id,
                        onClick = { selectedConsulateId = consulate.id },
                        label = { Text(consulate.namaKonsulat, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyberOrangePrimary.copy(alpha = 0.2f),
                            selectedLabelColor = CyberOrangePrimary
                        )
                    )
                }
                item {
                    IconButton(
                        onClick = { showAddConsulateDialog = true },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.AddCircleOutline, contentDescription = "Tambah Konsulat", tint = CyberOrangePrimary)
                    }
                }
            }

            // === TAB BODY CONTENT ===
            if (activeTab == 0) {
                // ==========================================
                // TAB 1: DAFTAR ARMADA & RUTE BUS MUDIK
                // ==========================================
                val filteredFleets = remember(mudikFleets, selectedConsulateId) {
                    if (selectedConsulateId == "ALL") mudikFleets
                    else mudikFleets.filter { it.consulateId == selectedConsulateId }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Daftar Bus Rombongan (${filteredFleets.size} Armada)",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextBoneWhite
                            )
                            Button(
                                onClick = { showAddFleetDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = CyberOrangePrimary),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_add_fleet")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("+ Tambah Bus", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (filteredFleets.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 40.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Belum ada armada bus terdaftar untuk konsulat ini.", color = TextBlueGrey, fontSize = 13.sp)
                            }
                        }
                    } else {
                        items(filteredFleets) { fleet ->
                            val passengersInFleet = mudikPassengers.filter { it.mudikFleetId == fleet.id }
                            val consulate = consulateRegions.find { it.id == fleet.consulateId }

                            MudikFleetCard(
                                fleet = fleet,
                                consulate = consulate,
                                passengers = passengersInFleet,
                                onViewManifest = {
                                    selectedFleetIdForManifest = fleet.id
                                    activeTab = 1
                                },
                                onPrintManifest = {
                                    val pdfFile = PdfReportGenerator.generateMudikBusManifestPdf(
                                        context = context,
                                        fleet = fleet,
                                        consulate = consulate,
                                        passengers = passengersInFleet,
                                        institution = institution
                                    )
                                    if (pdfFile != null) {
                                        Toast.makeText(context, "Manifest PDF Bus berhasil dibuat!", Toast.LENGTH_SHORT).show()
                                        PdfReportGenerator.openPdfFile(context, pdfFile, "Manifest ${fleet.namaArmada}")
                                    } else {
                                        Toast.makeText(context, "Gagal membuat berkas PDF.", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onChangeStatus = {
                                    fleetForStatusUpdate = fleet
                                },
                                onAddPassengerToBus = {
                                    selectedFleetIdForManifest = fleet.id
                                    showAddPassengerDialog = true
                                },
                                onTrackGps = {
                                    selectedFleetIdForManifest = fleet.id
                                    activeTab = 2
                                }
                            )
                        }
                    }
                }
            } else if (activeTab == 1) {
                // ==========================================
                // TAB 2: MANIFEST PENUMPANG & BOARDING
                // ==========================================
                // Fleet selector for manifest
                val availableFleets = if (selectedConsulateId == "ALL") mudikFleets else mudikFleets.filter { it.consulateId == selectedConsulateId }
                val currentSelectedFleet = mudikFleets.find { it.id == selectedFleetIdForManifest } ?: mudikFleets.firstOrNull()

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp)
                ) {
                    // Fleet chips selector
                    if (availableFleets.isNotEmpty()) {
                        Text(
                            text = "Pilih Armada Bus:",
                            fontSize = 11.sp,
                            color = TextBlueGrey,
                            modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(availableFleets) { flt ->
                                val count = mudikPassengers.count { it.mudikFleetId == flt.id }
                                FilterChip(
                                    selected = selectedFleetIdForManifest == flt.id,
                                    onClick = { selectedFleetIdForManifest = flt.id },
                                    label = {
                                        Text(
                                            text = "${flt.namaArmada.take(18)} ($count/${flt.kapasitasKursi})",
                                            fontSize = 11.sp,
                                            fontWeight = if (selectedFleetIdForManifest == flt.id) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CyberOrangePrimary.copy(alpha = 0.25f),
                                        selectedLabelColor = CyberOrangePrimary
                                    )
                                )
                            }
                        }
                    }

                    // Search and Boarding Filter Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Cari santri / tujuan...", fontSize = 11.sp, color = TextBlueGrey) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextBlueGrey, modifier = Modifier.size(16.dp)) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("mudik_search_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyberOrangePrimary,
                                unfocusedBorderColor = SlateBorder,
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            shape = RoundedCornerShape(8.dp)
                        )

                        // Filter Boarding Button
                        val boardingBtnLabel = when (boardingFilter) {
                            MudikBoardingStatus.SUDAH_NAIK_BUS -> "Naik"
                            MudikBoardingStatus.BELUM -> "Belum"
                            null -> "Semua"
                        }
                        Button(
                            onClick = {
                                boardingFilter = when (boardingFilter) {
                                    null -> MudikBoardingStatus.SUDAH_NAIK_BUS
                                    MudikBoardingStatus.SUDAH_NAIK_BUS -> MudikBoardingStatus.BELUM
                                    MudikBoardingStatus.BELUM -> null
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = when (boardingFilter) {
                                    MudikBoardingStatus.SUDAH_NAIK_BUS -> EmeraldPrimary
                                    MudikBoardingStatus.BELUM -> StatusError
                                    null -> Color(0xFF1E293B)
                                }
                            ),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier.height(46.dp)
                        ) {
                            Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(boardingBtnLabel, fontSize = 11.sp)
                        }
                    }

                    // Action buttons bar (Cetak PDF & Daftarkan Santri)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                if (currentSelectedFleet != null) {
                                    val consulate = consulateRegions.find { it.id == currentSelectedFleet.consulateId }
                                    val passengersForThisFleet = mudikPassengers.filter { it.mudikFleetId == currentSelectedFleet.id }
                                    val pdf = PdfReportGenerator.generateMudikBusManifestPdf(
                                        context = context,
                                        fleet = currentSelectedFleet,
                                        consulate = consulate,
                                        passengers = passengersForThisFleet,
                                        institution = institution
                                    )
                                    if (pdf != null) {
                                        Toast.makeText(context, "Manifest PDF resmi berhasil dibuat!", Toast.LENGTH_SHORT).show()
                                        PdfReportGenerator.openPdfFile(context, pdf, "Manifest ${currentSelectedFleet.namaArmada}")
                                    } else {
                                        Toast.makeText(context, "Gagal mencetak manifest.", Toast.LENGTH_SHORT).show()
                                    }
                                } else {
                                    Toast.makeText(context, "Pilih armada bus terlebih dahulu.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = GoldDark),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_export_manifest_pdf")
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Cetak Manifest PDF", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = { showAddPassengerDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_register_passenger")
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("+ Daftar Santri", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    // Filtered passenger list
                    val filteredPassengers = remember(mudikPassengers, selectedFleetIdForManifest, searchQuery, boardingFilter) {
                        mudikPassengers.filter { psg ->
                            (selectedFleetIdForManifest == null || psg.mudikFleetId == selectedFleetIdForManifest) &&
                            (boardingFilter == null || psg.statusBoarding == boardingFilter) &&
                            (searchQuery.isBlank() ||
                                psg.studentName.contains(searchQuery, ignoreCase = true) ||
                                psg.titikTurunPilihan.contains(searchQuery, ignoreCase = true) ||
                                psg.dormRoom.contains(searchQuery, ignoreCase = true))
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        if (filteredPassengers.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 40.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Tidak ada santri pada filter manifest ini.", color = TextBlueGrey, fontSize = 13.sp)
                                }
                            }
                        } else {
                            items(filteredPassengers, key = { it.id }) { psg ->
                                PassengerManifestItemCard(
                                    passenger = psg,
                                    onToggleBoarding = { onToggleBoarding(psg.id) },
                                    onTogglePayment = { onTogglePayment(psg.id) },
                                    onDelete = { onDeletePassenger(psg.id) }
                                )
                            }
                        }
                    }
                }
            } else {
                // ==========================================
                // TAB 3: LIVE GPS TRACKING ARMADA MUDIK
                // ==========================================
                val availableFleets = if (selectedConsulateId == "ALL") mudikFleets else mudikFleets.filter { it.consulateId == selectedConsulateId }
                val targetFleet = mudikFleets.find { it.id == selectedFleetIdForManifest }
                    ?: availableFleets.firstOrNull()
                    ?: mudikFleets.firstOrNull()

                MudikLiveGpsTrackingSection(
                    fleets = availableFleets.ifEmpty { mudikFleets },
                    selectedFleet = targetFleet,
                    activeTrackingFleetId = activeTrackingFleetId,
                    liveGpsPoint = liveGpsPoint,
                    canBroadcast = currentUser.role != UserRole.STUDENT,
                    onSelectFleet = { selectedFleetIdForManifest = it.id },
                    onRequestStartGps = { fleetId, checkpoint ->
                        if (LiveLocationTracker.hasLocationPermission(context)) {
                            onStartFleetGps(fleetId, checkpoint)
                            Toast.makeText(context, "Siaran GPS Live armada dimulai!", Toast.LENGTH_SHORT).show()
                        } else {
                            pendingGpsFleetId = fleetId
                            pendingGpsCheckpoint = checkpoint
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    },
                    onStopGps = { fleetId -> onStopFleetGps(fleetId) },
                    onUpdateCheckpoint = { fleetId, checkpoint -> onUpdateFleetCheckpoint(fleetId, checkpoint) }
                )
            }
        }
    }

    if (showAddFleetDialog) {
        AddMudikFleetDialog(
            consulateRegions = consulateRegions,
            onDismiss = { showAddFleetDialog = false },
            onSaveFleet = { newFleet ->
                onAddFleet(newFleet)
                selectedFleetIdForManifest = newFleet.id
                showAddFleetDialog = false
            }
        )
    }

    if (showAddPassengerDialog) {
        AddMudikPassengerDialog(
            students = students,
            mudikFleets = mudikFleets,
            mudikPassengers = mudikPassengers,
            initialFleetId = selectedFleetIdForManifest,
            onDismiss = { showAddPassengerDialog = false },
            onAddPassenger = onAddPassenger
        )
    }

    if (showAddConsulateDialog) {
        AddConsulateRegionDialog(
            onDismiss = { showAddConsulateDialog = false },
            onSaveConsulate = { newCon ->
                onAddConsulate(newCon)
                selectedConsulateId = newCon.id
                showAddConsulateDialog = false
            }
        )
    }

    fleetForStatusUpdate?.let { flt ->
        UpdateMudikFleetStatusDialog(
            fleet = flt,
            onDismiss = { fleetForStatusUpdate = null },
            onSelectStatus = { status ->
                onUpdateFleetStatus(flt.id, status)
                fleetForStatusUpdate = null
            }
        )
    }
}

