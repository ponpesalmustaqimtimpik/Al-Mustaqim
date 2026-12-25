package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.*
import com.example.data.repository.SimpRepository
import com.example.ui.theme.*

@Composable
fun CanteenTerminalDialog(
    menuItems: List<CanteenMenuItem>,
    students: List<Student>,
    rfidCards: Map<String, StudentRfidCard>,
    onDismiss: () -> Unit,
    onProcessTap: (
        studentId: String,
        amount: Long,
        items: List<CanteenOrderItem>,
        cashierName: String
    ) -> TapTransactionResult,
    // Verifikasi PIN kartu oleh repository (termasuk upgrade plaintext legacy -> PBKDF2);
    // null berarti dialog memverifikasi langsung terhadap pinHash tersimpan.
    onVerifyRfidPin: ((studentId: String, candidatePin: String) -> Boolean)? = null
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = context as? android.app.Activity
    val nfcStatus = remember { com.example.util.NfcReaderHelper.checkNfcStatus(context) }
    var lastReadPhysicalUid by remember { mutableStateOf<String?>(null) }
    var requirePinForCashier by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }

    var orderCart by remember { mutableStateOf<Map<String, Int>>(mapOf("menu_01" to 1, "menu_04" to 1)) }
    var terminalMode by remember { mutableStateOf("BELANJA") } // "BELANJA" or "TARIK_TUNAI_CASH"
    var cashWithdrawInput by remember { mutableStateOf("25000") }
    var cashAdminFeeInput by remember { mutableStateOf("0") }
    var selectedStudentId by remember { mutableStateOf(students.firstOrNull()?.id ?: "san_001") }
    var transactionResult by remember { mutableStateOf<TapTransactionResult?>(null) }
    var isSimulatingTap by remember { mutableStateOf(false) }
    var lastTapDispatchMs by remember { mutableStateOf(0L) }

    val parsedCashAmount = cashWithdrawInput.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val parsedCashFee = cashAdminFeeInput.filter { it.isDigit() }.toLongOrNull() ?: 0L

    val totalAmount = remember(terminalMode, orderCart, menuItems, parsedCashAmount, parsedCashFee) {
        if (terminalMode == "TARIK_TUNAI_CASH") {
            parsedCashAmount + parsedCashFee
        } else {
            orderCart.entries.sumOf { (itemId, qty) ->
                val item = menuItems.find { it.id == itemId }
                (item?.price ?: 0L) * qty
            }
        }
    }

    val buildActiveOrderItems: () -> List<CanteenOrderItem> = {
        if (terminalMode == "TARIK_TUNAI_CASH") {
            buildList {
                if (parsedCashAmount > 0L) {
                    add(
                        CanteenOrderItem(
                            item = CanteenMenuItem(
                                id = "cash_out_nominal",
                                name = "Tarik Tunai (Cash)",
                                category = "Penarikan Tunai",
                                price = parsedCashAmount
                            ),
                            quantity = 1
                        )
                    )
                }
                if (parsedCashFee > 0L) {
                    add(
                        CanteenOrderItem(
                            item = CanteenMenuItem(
                                id = "cash_out_admin_fee",
                                name = "Biaya Admin Tarik Tunai",
                                category = "Biaya Layanan",
                                price = parsedCashFee
                            ),
                            quantity = 1
                        )
                    )
                }
            }
        } else {
            orderCart.mapNotNull { (id, qty) ->
                menuItems.find { it.id == id }?.let { CanteenOrderItem(it, qty) }
            }
        }
    }

    val dispatchTap: (targetStudentId: String, cashierLabel: String) -> Unit = { targetStudentId, cashierLabel ->
        val now = System.currentTimeMillis()
        if (!isSimulatingTap && transactionResult == null && totalAmount > 0L && (now - lastTapDispatchMs) >= 1500L) {
            lastTapDispatchMs = now
            isSimulatingTap = true
            try {
                val orderItems = buildActiveOrderItems()
                transactionResult = onProcessTap(targetStudentId, totalAmount, orderItems, cashierLabel)
            } finally {
                isSimulatingTap = false
            }
        }
    }

    // Activate Real Android NFC Reader Mode while Canteen POS dialog is open
    DisposableEffect(activity, totalAmount, orderCart, terminalMode, parsedCashAmount, parsedCashFee, rfidCards) {
        com.example.util.NfcReaderHelper.enableForegroundReader(activity) { scannedUid ->
            if (isSimulatingTap || transactionResult != null) return@enableForegroundReader
            lastReadPhysicalUid = scannedUid
            val matchedStudentEntry = rfidCards.entries.find {
                it.value.rfidUid.equals(scannedUid, ignoreCase = true)
            }
            if (matchedStudentEntry == null) {
                transactionResult = TapTransactionResult.Rejected(
                    studentName = null,
                    rfidUid = scannedUid,
                    reasonTitle = "Kartu NFC Tidak Terdaftar",
                    reasonMessage = "Kartu NFC ($scannedUid) belum terdaftar pada santri mana pun",
                    rejectCode = RejectCode.CARD_NOT_FOUND
                )
            } else {
                val targetId = matchedStudentEntry.key
                selectedStudentId = targetId
                if (totalAmount > 0L) {
                    val cashierLabel = if (terminalMode == "TARIK_TUNAI_CASH") {
                        "Loket Tarik Tunai / Cash ($scannedUid)"
                    } else {
                        "Kasir NFC Fisik ($scannedUid)"
                    }
                    dispatchTap(targetId, cashierLabel)
                }
            }
        }
        onDispose {
            com.example.util.NfcReaderHelper.disableForegroundReader(activity)
        }
    }

    val selectedStudent = remember(selectedStudentId, students) {
        students.find { it.id == selectedStudentId } ?: students.firstOrNull()
    }

    val selectedCard = remember(selectedStudentId, rfidCards) {
        rfidCards[selectedStudentId]
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.94f)
                .testTag("canteen_terminal_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
            ) {
                // Header Terminal POS
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Brush.linearGradient(listOf(Color(0xFF06B6D4), EmeraldPrimary))),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PointOfSale,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Terminal Kasir & Tarik Tunai (Cash)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFCFFAFE)
                                ) {
                                    Text(
                                        text = if (nfcStatus.isEnabled) "NFC HARDWARE ON" else "CASH & NFC READY",
                                        color = Color(0xFF06B6D4),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Black,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = nfcStatus.statusLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { requirePinForCashier = !requirePinForCashier },
                            modifier = Modifier.testTag("toggle_cashier_pin_lock_button")
                        ) {
                            Icon(
                                imageVector = if (requirePinForCashier) Icons.Default.Lock else Icons.Default.LockOpen,
                                contentDescription = "Kunci PIN Transaksi",
                                tint = if (requirePinForCashier) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("close_terminal_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Tutup")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (transactionResult != null) {
                    // Display Result Receipt or Error
                    ResultSection(
                        result = transactionResult!!,
                        onNewTransaction = {
                            transactionResult = null
                            orderCart = mapOf("menu_01" to 1, "menu_04" to 1)
                        }
                    )
                } else {
                    // Mode Selector: Belanja Kantin vs Tarik Tunai (Cash)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = terminalMode == "BELANJA",
                            onClick = { terminalMode = "BELANJA" },
                            label = {
                                Text(
                                    text = "Belanja Kantin",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Default.Fastfood, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("terminal_mode_belanja")
                        )
                        FilterChip(
                            selected = terminalMode == "TARIK_TUNAI_CASH",
                            onClick = { terminalMode = "TARIK_TUNAI_CASH" },
                            label = {
                                Text(
                                    text = "Tarik Tunai",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldPrimary.copy(alpha = 0.2f),
                                selectedLabelColor = EmeraldPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("terminal_mode_tarik_tunai")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Main Terminal Body (Menu Cart or Cash Withdrawal + Tap Card Simulator)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (terminalMode == "TARIK_TUNAI_CASH") {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f))
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Default.Payments,
                                            contentDescription = null,
                                            tint = EmeraldPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Penarikan Uang Tunai",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Pilih Nominal Uang Tunai:",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(listOf(10_000L, 20_000L, 25_000L, 50_000L, 100_000L)) { nom ->
                                            val isSelected = parsedCashAmount == nom
                                            FilterChip(
                                                selected = isSelected,
                                                onClick = { cashWithdrawInput = nom.toString() },
                                                label = { Text(SimpRepository.formatRupiah(nom), fontSize = 11.sp) }
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    OutlinedTextField(
                                        value = cashWithdrawInput,
                                        onValueChange = { cashWithdrawInput = it.filter { c -> c.isDigit() } },
                                        label = { Text("Nominal Diterima (Rp)") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("terminal_cash_amount_input"),
                                        shape = RoundedCornerShape(10.dp)
                                    )


                                    Spacer(modifier = Modifier.height(10.dp))
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Uang Tunai (Cash) Diserahkan:", fontSize = 12.sp)
                                        Text(SimpRepository.formatRupiah(parsedCashAmount), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Total Potong Saldo:",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            text = SimpRepository.formatRupiah(totalAmount),
                                            fontWeight = FontWeight.Black,
                                            fontSize = 18.sp,
                                            color = EmeraldPrimary
                                        )
                                    }
                                }
                            }
                        } else {
                        // Menu Selector Section
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Default.Fastfood,
                                            contentDescription = null,
                                            tint = EmeraldPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Pilih Pesanan Makanan & Minuman",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                    }

                                    Text(
                                        text = "${orderCart.values.sum()} item",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                menuItems.chunked(2).forEach { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowItems.forEach { menuItem ->
                                            val qty = orderCart[menuItem.id] ?: 0
                                            Card(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(vertical = 3.dp),
                                                shape = RoundedCornerShape(10.dp),
                                                colors = CardDefaults.cardColors(
                                                    containerColor = if (qty > 0) EmeraldContainer.copy(alpha = 0.4f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                                ),
                                                border = androidx.compose.foundation.BorderStroke(
                                                    1.dp,
                                                    if (qty > 0) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                                )
                                            ) {
                                                Column(modifier = Modifier.padding(10.dp)) {
                                                    Text(
                                                        text = menuItem.name,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.sp,
                                                        maxLines = 1
                                                    )
                                                    Text(
                                                        text = SimpRepository.formatRupiah(menuItem.price),
                                                        fontSize = 11.sp,
                                                        color = EmeraldPrimary,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Spacer(modifier = Modifier.height(6.dp))

                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        IconButton(
                                                            onClick = {
                                                                if (qty > 0) {
                                                                    val updated = orderCart.toMutableMap()
                                                                    if (qty == 1) updated.remove(menuItem.id) else updated[menuItem.id] = qty - 1
                                                                    orderCart = updated
                                                                }
                                                            },
                                                            modifier = Modifier.size(28.dp)
                                                        ) {
                                                            Icon(Icons.Default.RemoveCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                                        }

                                                        Text(
                                                            text = "$qty",
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 12.sp
                                                        )

                                                        IconButton(
                                                            onClick = {
                                                                val updated = orderCart.toMutableMap()
                                                                updated[menuItem.id] = qty + 1
                                                                orderCart = updated
                                                            },
                                                            modifier = Modifier.size(28.dp)
                                                        ) {
                                                            Icon(Icons.Default.AddCircle, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        if (rowItems.size == 1) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Total Tagihan Kasir:",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = SimpRepository.formatRupiah(totalAmount),
                                        fontWeight = FontWeight.Black,
                                        fontSize = 18.sp,
                                        color = EmeraldPrimary
                                    )
                                }
                            }
                        }
                        }

                        // Student Card Selection (Who is tapping the card)
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.Badge,
                                        contentDescription = null,
                                        tint = DanaBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Pilih Santri",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(students) { st ->
                                        val card = rfidCards[st.id]
                                        val isSelected = selectedStudentId == st.id
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = { selectedStudentId = st.id },
                                            label = {
                                                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                                    Text(st.fullName, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal, fontSize = 11.sp)
                                                    Text(
                                                        text = "UID: ${card?.rfidUid ?: st.nis} · ${if (card?.isBlocked == true) "DIBLOKIR" else "Limit " + SimpRepository.formatRupiah(card?.dailySpendingLimit ?: 0)}",
                                                        fontSize = 9.sp,
                                                        color = if (card?.isBlocked == true) Color(0xFFC62828) else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = if (card?.isBlocked == true) Color(0xFFFFEBEE) else EmeraldContainer,
                                                selectedLabelColor = if (card?.isBlocked == true) Color(0xFFC62828) else EmeraldPrimary
                                            )
                                        )
                                    }
                                }

                                if (selectedCard != null && selectedStudent != null) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text(
                                                    text = "Status: ${if (selectedCard.isBlocked) "TERBLOKIR" else "AKTIF"} · Kantin: ${if (selectedCard.allowCanteen) "Diizinkan" else "Dibatasi"}",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (selectedCard.isBlocked || !selectedCard.allowCanteen) Color(0xFFC62828) else Color(0xFF06B6D4)
                                                )
                                                Text(
                                                    text = "Limit Harian: ${SimpRepository.formatRupiah(selectedCard.dailySpendingLimit)} · Sisa Hari Ini: ${SimpRepository.formatRupiah(selectedCard.remainingDailyLimit)}",
                                                    fontSize = 10.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }

                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = EmeraldContainer
                                            ) {
                                                Text(
                                                    text = if (selectedCard.pinHash.isNotBlank()) "PIN Terkonfigurasi" else "PIN Belum Diatur",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = EmeraldPrimary,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // NFC Reader Tap Target Visual Graphic
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(
                                    enabled = !isSimulatingTap && transactionResult == null && totalAmount > 0L
                                ) {
                                    if (requirePinForCashier) {
                                        showPinDialog = true
                                    } else {
                                        val cashierLabel = if (terminalMode == "TARIK_TUNAI_CASH") {
                                            "Loket Tarik Tunai (Cash) #01"
                                        } else {
                                            "Kasir Kantin Pesantren #01"
                                        }
                                        dispatchTap(selectedStudentId, cashierLabel)
                                    }
                                },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                            border = androidx.compose.foundation.BorderStroke(2.dp, GoldAccent)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.radialGradient(
                                                listOf(GoldAccent.copy(alpha = 0.8f), Color(0xFF0F172A))
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (terminalMode == "TARIK_TUNAI_CASH") Icons.Default.Payments else Icons.Default.Contactless,
                                        contentDescription = "Tap NFC / Tarik Tunai",
                                        tint = Color.White,
                                        modifier = Modifier.size(38.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = if (terminalMode == "TARIK_TUNAI_CASH") {
                                        "CAIRKAN UANG TUNAI"
                                    } else {
                                        "AREA TAP KARTU SISWA"
                                    },
                                    color = Color.White,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 13.sp,
                                    letterSpacing = 1.sp
                                )
                                Text(
                                    text = lastReadPhysicalUid?.let { "UID Kartu Fisik Terbaca: $it" }
                                        ?: if (terminalMode == "TARIK_TUNAI_CASH") {
                                            "Cairkan uang tunai langsung (Cash: ${SimpRepository.formatRupiah(parsedCashAmount)} + Cas: ${SimpRepository.formatRupiah(parsedCashFee)})"
                                        } else {
                                            "Dekatkan kartu fisik santri ke sensor belakang HP atau ketuk tombol di bawah"
                                        },
                                    color = if (lastReadPhysicalUid != null) GoldAccent else Color.White.copy(alpha = 0.7f),
                                    fontSize = 11.sp
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                Button(
                                    enabled = !isSimulatingTap && transactionResult == null && totalAmount > 0L,
                                    onClick = {
                                        if (requirePinForCashier) {
                                            showPinDialog = true
                                        } else {
                                            val cashierLabel = if (terminalMode == "TARIK_TUNAI_CASH") {
                                                "Loket Tarik Tunai (Cash) #01"
                                            } else {
                                                "Kasir Kantin Pesantren #01"
                                            }
                                            dispatchTap(selectedStudentId, cashierLabel)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("simulate_tap_button")
                                ) {
                                    Icon(
                                        imageVector = if (terminalMode == "TARIK_TUNAI_CASH") Icons.Default.Payments else Icons.Default.Nfc,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (terminalMode == "TARIK_TUNAI_CASH") {
                                            "CAIRKAN TUNAI / CASH (${SimpRepository.formatRupiah(totalAmount)})"
                                        } else {
                                            "TAP KARTU SEKARANG (${SimpRepository.formatRupiah(totalAmount)})"
                                        },
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPinDialog) {
        UnifiedAuthorizationDialog(
            mode = AuthorizationMode.PIN_OR_BIOMETRIC,
            title = "Kunci PIN & Biometrik SIMP",
            subtitle = "Otorisasi PIN/Biometrik Transaksi (${SimpRepository.formatRupiah(totalAmount)})",
            expectedPin = selectedCard?.pinHash ?: "",
            expectedPinLength = selectedCard?.pinLength ?: 0,
            onVerifyPassword = onVerifyRfidPin?.let { verify ->
                { candidate: String -> selectedCard?.let { card -> verify(card.studentId, candidate) } ?: false }
            },
            onVerified = {
                showPinDialog = false
                val cashierLabel = if (terminalMode == "TARIK_TUNAI_CASH") {
                    "Loket Tarik Tunai / Cash (Verified PIN)"
                } else {
                    "Kasir Kantin (Verified PIN)"
                }
                dispatchTap(selectedStudentId, cashierLabel)
            },
            onDismiss = { showPinDialog = false }
        )
    }
}

@Composable
private fun ResultSection(
    result: TapTransactionResult,
    onNewTransaction: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when (result) {
            is TapTransactionResult.Success -> {
                // Thermal POS Receipt Style
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF06B6D4))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFCFFAFE)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF06B6D4),
                                modifier = Modifier.size(32.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "PEMBAYARAN TAP BERHASIL",
                            fontWeight = FontWeight.Black,
                            fontSize = 16.sp,
                            color = Color(0xFFEA580C)
                        )
                        Text(
                            text = "Kantin Pesantren Al-Mustaqim",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = result.transactionId,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(modifier = Modifier.height(12.dp))

                        ReceiptLine("Santri Pembeli", "${result.studentName} (${result.studentNis})")
                        ReceiptLine("Waktu Transaksi", result.timestamp)
                        ReceiptLine("Item Belanja", result.itemsSummary)
                        ReceiptLine("Nominal Dibayar", SimpRepository.formatRupiah(result.amount), isBold = true)
                        ReceiptLine("Sisa Saldo Saku", SimpRepository.formatRupiah(result.remainingBalance))

                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(modifier = Modifier.height(8.dp))

                        ReceiptLine("Limit Harian", SimpRepository.formatRupiah(result.dailySpendingLimit))
                        ReceiptLine("Total Jajan Hari Ini", SimpRepository.formatRupiah(result.todaySpentAmount))
                        ReceiptLine("Sisa Kuota Belanja", SimpRepository.formatRupiah(result.remainingDailyLimit), isHighlighted = true)

                        if (result.isNotificationSentToGuardian) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFE3F2FD),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = DanaBlue, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Notifikasi belanja otomatis terkirim ke HP wali santri (${result.guardianName})",
                                        fontSize = 10.sp,
                                        color = Color(0xFF0D47A1),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        if (result.isLowBalanceAlertTriggered) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFFFF3E0),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFE65100), modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "⚠️ Saldo menipis! Notifikasi sistem telah dikirim ke wali santri untuk Setoran Saldo via DANA.",
                                        fontSize = 10.sp,
                                        color = Color(0xFFE65100),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            is TapTransactionResult.Rejected -> {
                // Rejected Alert Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEBEE)),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFE53935))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFFCDD2)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Cancel,
                                contentDescription = null,
                                tint = Color(0xFFC62828),
                                modifier = Modifier.size(32.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "TRANSAKSI DITOLAK",
                            fontWeight = FontWeight.Black,
                            fontSize = 16.sp,
                            color = Color(0xFFB71C1C)
                        )
                        Text(
                            text = result.reasonTitle,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = Color(0xFFC62828)
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = Color(0xFFEF9A9A))
                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = result.reasonMessage,
                            fontSize = 12.sp,
                            color = Color(0xFF37474F)
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.White,
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFFCDD2))
                        ) {
                            Text(
                                text = "Kode Penolakan: ${result.rejectCode.name}",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = Color(0xFFB71C1C),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Button(
            onClick = onNewTransaction,
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("new_transaction_button")
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Transaksi Kasir Baru", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ReceiptLine(
    label: String,
    value: String,
    isBold: Boolean = false,
    isHighlighted: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            fontSize = 11.sp,
            fontWeight = if (isBold || isHighlighted) FontWeight.Bold else FontWeight.Normal,
            color = if (isHighlighted) EmeraldPrimary else MaterialTheme.colorScheme.onSurface
        )
    }
}
