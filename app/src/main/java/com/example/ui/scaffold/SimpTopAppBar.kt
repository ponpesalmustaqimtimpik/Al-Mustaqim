package com.example.ui.scaffold

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.example.R
import com.example.data.model.AutoSyncStatus
import com.example.data.model.UserProfile
import com.example.data.repository.LiveSyncStatusMode
import com.example.data.repository.resolveLiveSyncIndicatorState
import com.example.ui.MainNavigationTab
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimpTopAppBar(
    currentUser: UserProfile,
    activeTab: MainNavigationTab = MainNavigationTab.DASHBOARD,
    isDarkMode: Boolean?,
    isCompactWidth: Boolean = false,
    roleNotificationCount: Int = 0,
    isOnline: Boolean = true,
    pendingSyncCount: Int = 0,
    autoSyncStatus: AutoSyncStatus = AutoSyncStatus.SYNCED,
    isFirebaseAuthConnected: Boolean = true,
    hasPendingCloudWrites: Boolean = false,
    onSyncIndicatorClick: () -> Unit = {},
    onNavigateBackToDashboard: () -> Unit = {},
    onOpenRoleNotifications: () -> Unit = {},
    onOpenGlobalSearch: () -> Unit,
    onToggleDarkMode: () -> Unit,
    onTogglePalette: () -> Unit,
    onSignOut: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior? = null
) {
    val visualMode = LocalAppVisualMode.current
    val isDashboard = activeTab == MainNavigationTab.DASHBOARD
    var menuExpanded by remember { mutableStateOf(false) }

    val modeIcon = when (visualMode) {
        AppVisualMode.MODE_GELAP -> Icons.Default.DarkMode
        AppVisualMode.MODE_GRADIAN -> Icons.Default.AutoAwesome
        AppVisualMode.MODE_WARNA_WARNI -> Icons.Default.Palette
        AppVisualMode.MODE_FULL_HITAM -> Icons.Default.Contrast
    }
    val modeAccentColor = when (visualMode) {
        AppVisualMode.MODE_GELAP -> CyberOrangePrimary
        AppVisualMode.MODE_GRADIAN -> Color(0xFFC084FC)
        AppVisualMode.MODE_WARNA_WARNI -> ColorfulNeonCyan
        AppVisualMode.MODE_FULL_HITAM -> GoldAccent
    }

    val liveSyncState = remember(
        isOnline,
        pendingSyncCount,
        autoSyncStatus,
        isFirebaseAuthConnected,
        hasPendingCloudWrites
    ) {
        resolveLiveSyncIndicatorState(
            isOnline = isOnline,
            pendingLocalQueueCount = pendingSyncCount,
            autoSyncStatus = autoSyncStatus,
            isFirebaseAuthConnected = isFirebaseAuthConnected,
            hasPendingCloudWrites = hasPendingCloudWrites
        )
    }
    val syncIcon = when (liveSyncState.mode) {
        LiveSyncStatusMode.LIVE_SYNCED -> Icons.Default.CloudDone
        LiveSyncStatusMode.SYNCING -> Icons.Default.CloudSync
        LiveSyncStatusMode.OFFLINE_WITH_QUEUE,
        LiveSyncStatusMode.OFFLINE -> Icons.Default.CloudOff
        LiveSyncStatusMode.LOCAL_STANDBY -> Icons.Default.CloudQueue
    }
    val syncTint = when (liveSyncState.mode) {
        LiveSyncStatusMode.LIVE_SYNCED -> Color(0xFF059669)
        LiveSyncStatusMode.SYNCING -> GoldDark
        LiveSyncStatusMode.OFFLINE_WITH_QUEUE,
        LiveSyncStatusMode.OFFLINE -> StatusError
        LiveSyncStatusMode.LOCAL_STANDBY -> Color(0xFF2563EB)
    }
    val syncStatusTitle = when (liveSyncState.mode) {
        LiveSyncStatusMode.LIVE_SYNCED -> "Cloud Tersinkron"
        LiveSyncStatusMode.SYNCING -> "Menyinkronkan Data..."
        LiveSyncStatusMode.OFFLINE_WITH_QUEUE -> "Offline ($pendingSyncCount antrean)"
        LiveSyncStatusMode.OFFLINE -> "Mode Offline"
        LiveSyncStatusMode.LOCAL_STANDBY -> "Cloud Siaga"
    }

    val scrollState = scrollBehavior?.state

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Transparent)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
    ) {
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                .testTag("simp_top_app_bar_status_spacer")
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Transparent)
                .clipToBounds()
                .testTag("simp_top_app_bar")
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    val fullHeight = placeable.height
                    val offsetPx = scrollState?.heightOffset
                        ?.roundToInt()
                        ?.coerceIn(-fullHeight, 0) ?: 0
                    val visibleHeight = (fullHeight + offsetPx).coerceAtLeast(0)
                    layout(placeable.width, visibleHeight) {
                        placeable.placeRelative(0, offsetPx)
                    }
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { size ->
                        if (scrollState != null && size.height > 0) {
                            val targetLimit = -size.height.toFloat()
                            if (scrollState.heightOffsetLimit != targetLimit) {
                                scrollState.heightOffsetLimit = targetLimit
                            }
                        }
                    }
            ) {
                // Latar belakang menubar penuh menggunakan Kop Surat resmi Pondok Pesantren Al-Mustaqim
                Image(
                    painter = painterResource(id = R.drawable.kop_surat_menubar_bg),
                    contentDescription = "Kop Surat Pondok Pesantren Al-Mustaqim",
                    contentScale = ContentScale.FillWidth,
                    alignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1400f / 347f)
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                )

                // Kontrol transparan agar seluruh Kop Surat terlihat jelas dan ikut ter-scroll
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.Center)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (!isDashboard) {
                        IconButton(
                            onClick = onNavigateBackToDashboard,
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = Color.Black.copy(alpha = 0.35f),
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .padding(start = 4.dp)
                                .testTag("appbar_back_to_dashboard_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Kembali ke Dashboard",
                                tint = Color.White
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.size(1.dp))
                    }

                    Box(modifier = Modifier.padding(end = 2.dp)) {
                        IconButton(
                            onClick = { menuExpanded = true },
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = Color.Transparent,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.testTag("appbar_menubar_dropdown_button")
                        ) {
                            if (roleNotificationCount > 0) {
                                BadgedBox(
                                    badge = {
                                        Badge(
                                            containerColor = StatusError,
                                            contentColor = Color.White
                                        ) {
                                            val badgeText = if (roleNotificationCount > 99) "99+" else "$roleNotificationCount"
                                            Text(
                                                text = badgeText,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = "Menu Cepat (${currentUser.role.title})",
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "Menu Cepat (${currentUser.role.title})",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            modifier = Modifier.testTag("appbar_menubar_dropdown_menu")
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(
                                            text = syncStatusTitle,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            text = "Ketuk untuk sinkronisasi manual",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = syncIcon,
                                        contentDescription = liveSyncState.contentDescription,
                                        tint = syncTint
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onSyncIndicatorClick()
                                },
                                modifier = Modifier.testTag("appbar_offline_sync_indicator")
                            )

                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "Notifikasi",
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp
                                        )
                                        if (roleNotificationCount > 0) {
                                            Badge(
                                                containerColor = StatusError,
                                                contentColor = Color.White
                                            ) {
                                                Text(
                                                    text = if (roleNotificationCount > 99) "99+" else "$roleNotificationCount",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (roleNotificationCount > 0) Icons.Default.NotificationsActive else Icons.Default.NotificationsNone,
                                        contentDescription = "Notifikasi Tanggung Jawab ${currentUser.role.title}",
                                        tint = if (roleNotificationCount > 0) modeAccentColor else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onOpenRoleNotifications()
                                },
                                modifier = Modifier.testTag("appbar_leave_notification_bell")
                            )

                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Pencarian Cepat",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = "Pencarian Global Cepat"
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onOpenGlobalSearch()
                                },
                                modifier = Modifier.testTag("appbar_global_search_button")
                            )

                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Mode: ${visualMode.title}",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = modeIcon,
                                        contentDescription = "Ganti Mode (${visualMode.title})",
                                        tint = modeAccentColor
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onToggleDarkMode()
                                },
                                modifier = Modifier.testTag("appbar_theme_toggle_button")
                            )

                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Ganti Warna Tema",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Palette,
                                        contentDescription = "Ganti Mode Warna",
                                        tint = modeAccentColor
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onTogglePalette()
                                },
                                modifier = Modifier.testTag("appbar_palette_toggle_button")
                            )

                            HorizontalDivider()

                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Keluar",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = StatusError
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Logout,
                                        contentDescription = "Keluar",
                                        tint = StatusError
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onSignOut()
                                },
                                modifier = Modifier.testTag("appbar_signout_button")
                            )
                        }
                    }
                }
            }
        }
    }
}
