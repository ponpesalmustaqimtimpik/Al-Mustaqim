package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Speed
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Tipe Widget yang tersedia pada Dashboard Super Admin.
 * Pengguna Super Admin dapat mengaktifkan/menonaktifkan dan mengubah urutan tampilan
 * informasi sesuai preferensi kerja (misal: grafik populasi di atas, ringkasan keuangan, notifikasi terbaru, dll).
 */
enum class SuperAdminWidgetType(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: String,
    val icon: ImageVector
) {
    EXECUTIVE_AUTHORITY(
        id = "executive_authority",
        title = "Otoritas",
        subtitle = "Pusat role staf",
        category = "Otoritas",
        icon = Icons.Default.AdminPanelSettings
    ),
    POPULATION_GRAPH(
        id = "population_graph",
        title = "Grafik Populasi",
        subtitle = "Tren pertumbuhan",
        category = "Demografi",
        icon = Icons.Default.Groups
    ),
    FINANCIAL_SUMMARY(
        id = "financial_summary",
        title = "Ringkasan Keuangan",
        subtitle = "Syahriyah & uang saku",
        category = "Keuangan",
        icon = Icons.Default.AccountBalanceWallet
    ),
    RECENT_NOTIFICATIONS(
        id = "recent_notifications",
        title = "Warta & Izin",
        subtitle = "Agenda & antrean izin",
        category = "Informasi",
        icon = Icons.Default.Campaign
    ),
    INTERACTIVE_ANALYTICS(
        id = "interactive_analytics",
        title = "Analitik Kehadiran",
        subtitle = "Tren presensi 7 hari",
        category = "Akademik",
        icon = Icons.Default.AutoGraph
    ),
    EXECUTIVE_KPI_STATS(
        id = "executive_kpi_stats",
        title = "Indikator Utama",
        subtitle = "Santri, tagihan & izin",
        category = "Ringkasan",
        icon = Icons.Default.Speed
    )
}

/**
 * Konfigurasi status dan posisi urutan widget.
 */
data class SuperAdminWidgetConfig(
    val type: SuperAdminWidgetType,
    val isVisible: Boolean = true,
    val order: Int
) {
    companion object {
        fun defaultList(): List<SuperAdminWidgetConfig> = listOf(
            SuperAdminWidgetConfig(SuperAdminWidgetType.EXECUTIVE_AUTHORITY, isVisible = true, order = 0),
            SuperAdminWidgetConfig(SuperAdminWidgetType.POPULATION_GRAPH, isVisible = true, order = 1),
            SuperAdminWidgetConfig(SuperAdminWidgetType.FINANCIAL_SUMMARY, isVisible = true, order = 2),
            SuperAdminWidgetConfig(SuperAdminWidgetType.RECENT_NOTIFICATIONS, isVisible = true, order = 3),
            SuperAdminWidgetConfig(SuperAdminWidgetType.INTERACTIVE_ANALYTICS, isVisible = true, order = 4),
            SuperAdminWidgetConfig(SuperAdminWidgetType.EXECUTIVE_KPI_STATS, isVisible = true, order = 5)
        )

        fun populationFocusList(): List<SuperAdminWidgetConfig> = listOf(
            SuperAdminWidgetConfig(SuperAdminWidgetType.POPULATION_GRAPH, isVisible = true, order = 0),
            SuperAdminWidgetConfig(SuperAdminWidgetType.INTERACTIVE_ANALYTICS, isVisible = true, order = 1),
            SuperAdminWidgetConfig(SuperAdminWidgetType.RECENT_NOTIFICATIONS, isVisible = true, order = 2),
            SuperAdminWidgetConfig(SuperAdminWidgetType.FINANCIAL_SUMMARY, isVisible = true, order = 3),
            SuperAdminWidgetConfig(SuperAdminWidgetType.EXECUTIVE_AUTHORITY, isVisible = true, order = 4),
            SuperAdminWidgetConfig(SuperAdminWidgetType.EXECUTIVE_KPI_STATS, isVisible = true, order = 5)
        )

        fun financialFocusList(): List<SuperAdminWidgetConfig> = listOf(
            SuperAdminWidgetConfig(SuperAdminWidgetType.FINANCIAL_SUMMARY, isVisible = true, order = 0),
            SuperAdminWidgetConfig(SuperAdminWidgetType.EXECUTIVE_KPI_STATS, isVisible = true, order = 1),
            SuperAdminWidgetConfig(SuperAdminWidgetType.POPULATION_GRAPH, isVisible = true, order = 2),
            SuperAdminWidgetConfig(SuperAdminWidgetType.RECENT_NOTIFICATIONS, isVisible = true, order = 3),
            SuperAdminWidgetConfig(SuperAdminWidgetType.EXECUTIVE_AUTHORITY, isVisible = true, order = 4),
            SuperAdminWidgetConfig(SuperAdminWidgetType.INTERACTIVE_ANALYTICS, isVisible = true, order = 5)
        )

        fun minimalFocusList(): List<SuperAdminWidgetConfig> = listOf(
            SuperAdminWidgetConfig(SuperAdminWidgetType.FINANCIAL_SUMMARY, isVisible = true, order = 0),
            SuperAdminWidgetConfig(SuperAdminWidgetType.POPULATION_GRAPH, isVisible = true, order = 1),
            SuperAdminWidgetConfig(SuperAdminWidgetType.RECENT_NOTIFICATIONS, isVisible = true, order = 2),
            SuperAdminWidgetConfig(SuperAdminWidgetType.EXECUTIVE_AUTHORITY, isVisible = false, order = 3),
            SuperAdminWidgetConfig(SuperAdminWidgetType.INTERACTIVE_ANALYTICS, isVisible = false, order = 4),
            SuperAdminWidgetConfig(SuperAdminWidgetType.EXECUTIVE_KPI_STATS, isVisible = false, order = 5)
        )
    }
}
