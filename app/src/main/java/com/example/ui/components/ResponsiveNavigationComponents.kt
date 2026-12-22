package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AutoSyncState
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.ui.MainNavigationTab
import com.example.ui.allowedTabsForRole
import com.example.ui.bottomNavTabsForRole
import com.example.ui.theme.*

data class TabVisualMeta(
    val tab: MainNavigationTab,
    val shortLabel: String,
    val fullTitle: String,
    val subtitle: String,
    val icon: ImageVector,
    val accentColor: Color
)

fun getTabVisualMeta(tab: MainNavigationTab, role: UserRole): TabVisualMeta {
    return when (tab) {
        MainNavigationTab.DASHBOARD -> TabVisualMeta(
            tab = tab,
            shortLabel = "Beranda",
            fullTitle = "Beranda",
            subtitle = "Ringkasan ${role.title}",
            icon = Icons.Default.Dashboard,
            accentColor = EmeraldPrimary
        )
        MainNavigationTab.STUDENTS -> TabVisualMeta(
            tab = tab,
            shortLabel = "Santri",
            fullTitle = "Data Santri",
            subtitle = "Biodata & kamar",
            icon = Icons.Default.Groups,
            accentColor = EmeraldPrimary
        )
        MainNavigationTab.EDUCATION -> TabVisualMeta(
            tab = tab,
            shortLabel = "Tahfidz",
            fullTitle = "Tahfidz",
            subtitle = "Setoran & murajaah",
            icon = Icons.AutoMirrored.Filled.MenuBook,
            accentColor = GenZPurple
        )
        MainNavigationTab.ATTENDANCE -> TabVisualMeta(
            tab = tab,
            shortLabel = "Presensi",
            fullTitle = "Presensi",
            subtitle = "Absen & izin",
            icon = Icons.Default.AssignmentTurnedIn,
            accentColor = EmeraldPrimary
        )
        MainNavigationTab.FINANCE -> TabVisualMeta(
            tab = tab,
            shortLabel = if (role.isPersonalScopeOnly) "Saku" else "Keuangan",
            fullTitle = if (role.isPersonalScopeOnly) "Uang Saku" else "Keuangan",
            subtitle = when {
                role.isPersonalScopeOnly -> "Saldo & mutasi"
                role == UserRole.STUDENT_OFFICER -> "Akses bersandi"
                else -> "Syahriah & kas"
            },
            icon = Icons.Default.AccountBalanceWallet,
            accentColor = DanaBlue
        )
        MainNavigationTab.BILLING_PROOF -> TabVisualMeta(
            tab = tab,
            shortLabel = "Tagihan",
            fullTitle = "Tagihan",
            subtitle = "Bukti bayar",
            icon = Icons.AutoMirrored.Filled.ReceiptLong,
            accentColor = GoldDark
        )
        MainNavigationTab.HEALTH_DESK -> TabVisualMeta(
            tab = tab,
            shortLabel = "UKS",
            fullTitle = "UKS",
            subtitle = "Kesehatan santri",
            icon = Icons.Default.LocalHospital,
            accentColor = StatusError
        )
        MainNavigationTab.DISCIPLINE -> TabVisualMeta(
            tab = tab,
            shortLabel = "Disiplin",
            fullTitle = "Disiplin",
            subtitle = "Poin & ta'zir",
            icon = Icons.Default.Gavel,
            accentColor = Color(0xFFB45309)
        )
        MainNavigationTab.LAUNDRY -> TabVisualMeta(
            tab = tab,
            shortLabel = "Cucian",
            fullTitle = "Cucian",
            subtitle = "Status cucian",
            icon = Icons.Default.LocalLaundryService,
            accentColor = StatusInfo
        )
        MainNavigationTab.PIKET_SAMBANGAN -> TabVisualMeta(
            tab = tab,
            shortLabel = "Piket",
            fullTitle = "Piket & Ro'an",
            subtitle = "Tabel piket & tamu",
            icon = Icons.Default.CleaningServices,
            accentColor = EmeraldPrimary
        )
        MainNavigationTab.NOTIFICATION_SETTINGS -> TabVisualMeta(
            tab = tab,
            shortLabel = "Notif",
            fullTitle = "Notifikasi",
            subtitle = "Pengingat otomatis",
            icon = Icons.Default.NotificationsActive,
            accentColor = GoldDark
        )
        MainNavigationTab.ANNOUNCEMENTS -> TabVisualMeta(
            tab = tab,
            shortLabel = "Info",
            fullTitle = "Pusat Pemberitahuan",
            subtitle = "Siaran WA & info",
            icon = Icons.Default.Campaign,
            accentColor = EmeraldPrimary
        )
        MainNavigationTab.ADMIN_MASTER_DATA -> TabVisualMeta(
            tab = tab,
            shortLabel = "Master",
            fullTitle = "Master Data",
            subtitle = "Guru, kitab & kelas",
            icon = Icons.Default.Storage,
            accentColor = Color(0xFF1E40AF)
        )
        MainNavigationTab.ADMIN_AUDIT_LOG -> TabVisualMeta(
            tab = tab,
            shortLabel = "Audit",
            fullTitle = "Audit Log",
            subtitle = "Riwayat aktivitas",
            icon = Icons.Default.Security,
            accentColor = Color(0xFF0E6EB8)
        )
        MainNavigationTab.ADMIN_BACKUP -> TabVisualMeta(
            tab = tab,
            shortLabel = "Cadang",
            fullTitle = "Cadang & Sinkron",
            subtitle = "Sync semua data",
            icon = Icons.Default.CloudSync,
            accentColor = EmeraldPrimary
        )
        MainNavigationTab.SUPER_ADMIN_USER_MANAGEMENT -> TabVisualMeta(
            tab = tab,
            shortLabel = "Akun",
            fullTitle = "Role & Akun",
            subtitle = "User & password",
            icon = Icons.Default.AdminPanelSettings,
            accentColor = Color(0xFF6B21A8)
        )
        MainNavigationTab.REPORTS -> TabVisualMeta(
            tab = tab,
            shortLabel = "Laporan",
            fullTitle = "Laporan PDF",
            subtitle = "Cetak rekap",
            icon = Icons.Default.PictureAsPdf,
            accentColor = GoldDark
        )
        MainNavigationTab.SETTINGS -> TabVisualMeta(
            tab = tab,
            shortLabel = "Setelan",
            fullTitle = "Setelan",
            subtitle = "Tema, PIN & Cloud",
            icon = Icons.Default.Settings,
            accentColor = EmeraldPrimary
        )
        MainNavigationTab.DORMITORY -> TabVisualMeta(
            tab = tab,
            shortLabel = "Asrama",
            fullTitle = "Asrama & Kamar",
            subtitle = "Kamar & Mutasi",
            icon = Icons.Default.Hotel,
            accentColor = Color(0xFF3B82F6)
        )
        MainNavigationTab.MADIN_EVALUATION -> TabVisualMeta(
            tab = tab,
            shortLabel = "Madin",
            fullTitle = "Nilai Madin",
            subtitle = "Evaluasi & E-Rapor",
            icon = Icons.Default.Grade,
            accentColor = CyberOrangePrimary
        )
        MainNavigationTab.MUDIK_MANAGEMENT -> TabVisualMeta(
            tab = tab,
            shortLabel = "Mudik",
            fullTitle = "Mudik Bersama",
            subtitle = "Armada & Boarding",
            icon = Icons.Default.DirectionsBus,
            accentColor = Color(0xFFF97316)
        )
        MainNavigationTab.DAPUR_SANTRI -> TabVisualMeta(
            tab = tab,
            shortLabel = "Dapur",
            fullTitle = "Dapur Santri",
            subtitle = "Akses bersandi",
            icon = Icons.Default.RestaurantMenu,
            accentColor = StatusDeductedGreen
        )
        MainNavigationTab.ANALYTICS_DASHBOARD -> TabVisualMeta(
            tab = tab,
            shortLabel = "Statistik",
            fullTitle = "Statistik Presensi & Bayar",
            subtitle = "Grafik Recharts Live",
            icon = Icons.Default.BarChart,
            accentColor = DanaBlue
        )
        MainNavigationTab.PPDB -> TabVisualMeta(
            tab = tab,
            shortLabel = "PPDB",
            fullTitle = "Penerimaan Santri Baru",
            subtitle = "Pendaftaran & Seleksi",
            icon = Icons.Default.School,
            accentColor = CyberOrangePrimary
        )
    }
}

/**
 * Responsive Grid Card displayed inside DashboardScreen for ALL 8 roles.
 * Automatically adapts column count (2 on compact, 3 on medium, 4 on expanded/tablet)
 * using sleek horizontal tiles with zero empty space.
 */
@Composable
fun RoleResponsiveModulesHubCard(
    currentUser: UserProfile,
    onNavigateToTab: (MainNavigationTab) -> Unit,
    onOpenRoleSwitcher: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryTabs = remember(currentUser.role) {
        bottomNavTabsForRole(currentUser.role).filter {
            it != MainNavigationTab.DASHBOARD && it != MainNavigationTab.NOTIFICATION_SETTINGS
        }
    }
    val secondaryTabs = remember(currentUser.role) {
        val allowed = allowedTabsForRole(currentUser.role)
        allowed.filter {
            it != MainNavigationTab.DASHBOARD &&
                it != MainNavigationTab.NOTIFICATION_SETTINGS &&
                it !in primaryTabs
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("role_responsive_modules_hub_card"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val columns = when {
                maxWidth < 480.dp -> 2
                maxWidth < 780.dp -> 3
                else -> 4
            }

            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(EmeraldPrimary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.GridView,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Menu Cepat (${currentUser.role.title})",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "${primaryTabs.size + secondaryTabs.size} Fitur Aktif",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Section 1: Menu Utama
                Text(
                    text = "UTAMA (${primaryTabs.size})",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = EmeraldPrimary
                )

                AdaptiveModuleGrid(
                    tabs = primaryTabs,
                    role = currentUser.role,
                    columns = columns,
                    onSelectTab = onNavigateToTab
                )

                // Section 2: Sub-Menu & Layanan Tambahan
                if (secondaryTabs.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    Text(
                        text = "LAINNYA (${secondaryTabs.size})",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    AdaptiveModuleGrid(
                        tabs = secondaryTabs,
                        role = currentUser.role,
                        columns = columns,
                        onSelectTab = onNavigateToTab
                    )
                }
            }
        }
    }
}

@Composable
private fun AdaptiveModuleGrid(
    tabs: List<MainNavigationTab>,
    role: UserRole,
    columns: Int,
    onSelectTab: (MainNavigationTab) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        tabs.chunked(columns).forEach { rowTabs ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowTabs.forEach { tab ->
                    val meta = getTabVisualMeta(tab, role)
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectTab(tab) }
                            .testTag("hub_module_card_${tab.name.lowercase()}"),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.40f),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (tab == MainNavigationTab.MADIN_EVALUATION) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.White)
                                        .border(1.dp, GoldAccent.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                                        .padding(2.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.logo_imtihan),
                                        contentDescription = meta.fullTitle,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(meta.accentColor.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = meta.icon,
                                        contentDescription = meta.fullTitle,
                                        tint = meta.accentColor,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(7.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = meta.shortLabel,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = meta.subtitle,
                                    fontSize = 9.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                val emptySlots = columns - rowTabs.size
                repeat(emptySlots) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
