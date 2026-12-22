package com.example.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * 4 Mode Visual Utama sesuai permintaan pengguna:
 * 1. MODE_GELAP       : Mode Gelap (Deep Slate Navy & Cyber Orange)
 * 2. MODE_GRADIAN     : Mode Gradian (Aurora Ungu-Indigo-Oranye)
 * 3. MODE_WARNA_WARNI : Mode Warna-Warni (Neon Multi-Warna Kontras Tinggi)
 * 4. MODE_FULL_HITAM  : Mode Full Hitam (AMOLED #000000 Pekat)
 */
enum class AppVisualMode(
    val title: String,
    val shortLabel: String,
    val subtitle: String
) {
    MODE_GELAP(
        title = "Mode Gelap",
        shortLabel = "Gelap",
        subtitle = "Gelap Elegan & Oranye Kontras"
    ),
    MODE_GRADIAN(
        title = "Mode Gradian",
        shortLabel = "Gradian",
        subtitle = "Latar Gradian Halus & Modern"
    ),
    MODE_WARNA_WARNI(
        title = "Mode Warna-Warni",
        shortLabel = "Warna-Warni",
        subtitle = "Aksen Neon Multi-Warna Cerah"
    ),
    MODE_FULL_HITAM(
        title = "Mode Full Hitam",
        shortLabel = "Full Hitam",
        subtitle = "Layar Hitam Pekat #000000 AMOLED"
    );

    fun next(): AppVisualMode {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

val LocalAppVisualMode = staticCompositionLocalOf { AppVisualMode.MODE_FULL_HITAM }

// 1. Mode Gelap ColorScheme
private val DarkModeColorScheme = darkColorScheme(
    primary = CyberOrangePrimary,
    onPrimary = Color.White,
    primaryContainer = SlateCardSurface,
    onPrimaryContainer = TextBoneWhite,
    secondary = CyberOrangeDark,
    onSecondary = Color.White,
    secondaryContainer = SlateSurfaceVariant,
    onSecondaryContainer = TextBoneWhite,
    tertiary = GenZSky,
    onTertiary = Color.White,
    tertiaryContainer = SlateSurfaceVariant,
    onTertiaryContainer = TextBoneWhite,
    background = DeepNavyBackground,
    surface = SlateCardSurface,
    onBackground = TextBoneWhite,
    onSurface = TextBoneWhite,
    surfaceVariant = SlateSurfaceVariant,
    onSurfaceVariant = TextBlueGrey,
    outline = SlateBorder,
    outlineVariant = SlateBorder
)

// 2. Mode Gradian ColorScheme
private val GradientModeColorScheme = darkColorScheme(
    primary = CyberOrangeLight,
    onPrimary = Color(0xFF090D16),
    primaryContainer = GradientCardSurface,
    onPrimaryContainer = TextBoneWhite,
    secondary = GenZPurple,
    onSecondary = Color.White,
    secondaryContainer = GradientSurfaceVariant,
    onSecondaryContainer = TextBoneWhite,
    tertiary = GenZCyan,
    onTertiary = Color.White,
    tertiaryContainer = GradientSurfaceVariant,
    onTertiaryContainer = TextBoneWhite,
    background = GradientIndigoDeep,
    surface = GradientCardSurface,
    onBackground = TextBoneWhite,
    onSurface = TextBoneWhite,
    surfaceVariant = GradientSurfaceVariant,
    onSurfaceVariant = Color(0xFFC4B5FD),
    outline = GradientBorderColor,
    outlineVariant = Color(0xFF4C1D95)
)

// 3. Mode Warna-Warni ColorScheme
private val ColorfulModeColorScheme = darkColorScheme(
    primary = ColorfulNeonPink,
    onPrimary = Color.White,
    primaryContainer = ColorfulCardSurface,
    onPrimaryContainer = TextBoneWhite,
    secondary = ColorfulNeonCyan,
    onSecondary = Color(0xFF042F2E),
    secondaryContainer = ColorfulSurfaceVariant,
    onSecondaryContainer = Color(0xFFCCFBF1),
    tertiary = ColorfulNeonYellow,
    onTertiary = Color(0xFF1E1B4B),
    tertiaryContainer = ColorfulSurfaceVariant,
    onTertiaryContainer = Color(0xFFFEF08A),
    background = ColorfulBgStart,
    surface = ColorfulCardSurface,
    onBackground = TextBoneWhite,
    onSurface = TextBoneWhite,
    surfaceVariant = ColorfulSurfaceVariant,
    onSurfaceVariant = Color(0xFFE9D5FF),
    outline = ColorfulNeonPurple,
    outlineVariant = Color(0xFF7E22CE)
)

// 4. Mode Full Hitam (AMOLED #000000) ColorScheme
private val FullBlackModeColorScheme = darkColorScheme(
    primary = CyberOrangePrimary,
    onPrimary = Color.White,
    primaryContainer = PitchBlackSurface,
    onPrimaryContainer = Color.White,
    secondary = GoldAccent,
    onSecondary = Color.Black,
    secondaryContainer = PitchBlackVariant,
    onSecondaryContainer = Color.White,
    tertiary = ColorfulNeonCyan,
    onTertiary = Color.Black,
    tertiaryContainer = PitchBlackVariant,
    onTertiaryContainer = Color.White,
    background = PitchBlackBackground,
    surface = PitchBlackSurface,
    onBackground = Color.White,
    onSurface = Color.White,
    surfaceVariant = PitchBlackVariant,
    onSurfaceVariant = Color(0xFFD4D4D8),
    outline = PitchBlackBorder,
    outlineVariant = Color(0xFF1F1F28)
)

@Composable
fun rememberAppBackgroundBrush(mode: AppVisualMode = LocalAppVisualMode.current): Brush {
    return remember(mode) {
        when (mode) {
            AppVisualMode.MODE_GELAP -> Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF090D16),
                    Color(0xFF0F172A),
                    Color(0xFF111827)
                )
            )
            AppVisualMode.MODE_GRADIAN -> Brush.linearGradient(
                colors = listOf(
                    Color(0xFF070514),
                    Color(0xFF1E1B4B),
                    Color(0xFF3B0764),
                    Color(0xFF431407)
                )
            )
            AppVisualMode.MODE_WARNA_WARNI -> Brush.linearGradient(
                colors = listOf(
                    Color(0xFF090418),
                    Color(0xFF2E1065),
                    Color(0xFF4A044E),
                    Color(0xFF083344),
                    Color(0xFF3B1206)
                )
            )
            AppVisualMode.MODE_FULL_HITAM -> Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF000000),
                    Color(0xFF000000),
                    Color(0xFF050508)
                )
            )
        }
    }
}

@Composable
fun rememberAppHeaderBrush(mode: AppVisualMode = LocalAppVisualMode.current): Brush {
    return remember(mode) {
        when (mode) {
            AppVisualMode.MODE_GELAP -> Brush.horizontalGradient(
                colors = listOf(
                    Color(0xFF0F172A),
                    Color(0xFF1E293B),
                    Color(0xFF3B1206)
                )
            )
            AppVisualMode.MODE_GRADIAN -> Brush.horizontalGradient(
                colors = listOf(
                    Color(0xFF1E1B4B),
                    Color(0xFF581C87),
                    Color(0xFF9A3412),
                    Color(0xFFEA580C)
                )
            )
            AppVisualMode.MODE_WARNA_WARNI -> Brush.horizontalGradient(
                colors = listOf(
                    Color(0xFFFF2E93),
                    Color(0xFFA855F7),
                    Color(0xFF06B6D4),
                    Color(0xFFF97316)
                )
            )
            AppVisualMode.MODE_FULL_HITAM -> Brush.horizontalGradient(
                colors = listOf(
                    Color(0xFF000000),
                    Color(0xFF0A0A0E),
                    Color(0xFF18181B)
                )
            )
        }
    }
}

@Composable
fun rememberHeroCardBrush(mode: AppVisualMode = LocalAppVisualMode.current): Brush {
    return remember(mode) {
        when (mode) {
            AppVisualMode.MODE_GELAP -> Brush.linearGradient(
                colors = listOf(
                    Color(0xFF1E293B),
                    Color(0xFF7C2D12),
                    Color(0xFFEA580C)
                )
            )
            AppVisualMode.MODE_GRADIAN -> Brush.linearGradient(
                colors = listOf(
                    Color(0xFF4F46E5),
                    Color(0xFF9333EA),
                    Color(0xFFEC4899),
                    Color(0xFFF97316)
                )
            )
            AppVisualMode.MODE_WARNA_WARNI -> Brush.linearGradient(
                colors = listOf(
                    Color(0xFFFF2E93),
                    Color(0xFF8B5CF6),
                    Color(0xFF06B6D4),
                    Color(0xFF10B981),
                    Color(0xFFF59E0B)
                )
            )
            AppVisualMode.MODE_FULL_HITAM -> Brush.linearGradient(
                colors = listOf(
                    Color(0xFF050505),
                    Color(0xFF121218),
                    Color(0xFF271206)
                )
            )
        }
    }
}

@Composable
fun SimpTheme(
    visualMode: AppVisualMode = AppVisualMode.MODE_GRADIAN,
    darkTheme: Boolean = true,
    isClassicTheme: Boolean = false,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when (visualMode) {
        AppVisualMode.MODE_GELAP -> DarkModeColorScheme
        AppVisualMode.MODE_GRADIAN -> GradientModeColorScheme
        AppVisualMode.MODE_WARNA_WARNI -> ColorfulModeColorScheme
        AppVisualMode.MODE_FULL_HITAM -> FullBlackModeColorScheme
    }

    CompositionLocalProvider(
        LocalAppVisualMode provides visualMode,
        LocalContentColor provides colorScheme.onBackground
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
