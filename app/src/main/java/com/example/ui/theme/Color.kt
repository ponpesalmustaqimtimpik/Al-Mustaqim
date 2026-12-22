package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// ==========================================
// 4 VISUAL MODES PALETTE:
// 1. MODE GELAP (Deep Slate & Cyber Orange)
// 2. MODE GRADIAN (Aurora Multi-Stop Purple-Indigo-Orange Gradient)
// 3. MODE WARNA-WARNI (Vibrant Neon Pink, Cyan, Purple, Gold, Orange)
// 4. MODE FULL HITAM (Pure AMOLED #000000 Pitch Black & High-Contrast Neon/Gold)
// ==========================================

// Primary Cyber Orange Action Accent (#F97316 & #EA580C)
val CyberOrangePrimary = Color(0xFFF97316) // #F97316 Vivid Cyber Orange CTA
val CyberOrangeDark = Color(0xFFEA580C)    // #EA580C Deep Action Orange
val CyberOrangeLight = Color(0xFFFB923C)   // Soft Orange Accent
val CyberOrangeContainer = Color(0xFF27272A) // Dark Zinc Container
val OnCyberOrangeContainer = Color(0xFFF8FAFC)

// Full Black & Deep Dark Surface Colors
val PitchBlackBackground = Color(0xFF000000) // #000000 Full Hitam AMOLED
val PitchBlackSurface = Color(0xFF0A0A0E)    // #0A0A0E Kartu Full Hitam
val PitchBlackVariant = Color(0xFF14141C)    // #14141C Elemen Sekunder Full Hitam
val PitchBlackBorder = Color(0xFF272732)     // #272732 Garis Tepi Full Hitam

val DeepNavyBackground = Color(0xFF090D16) // #090D16 Mode Gelap Pekat
val SlateCardSurface = Color(0xFF161F33)   // #161F33 Latar Kontainer / Kartu Gelap
val SlateSurfaceVariant = Color(0xFF1E293B)// #1E293B Variant Surface
val TextBoneWhite = Color(0xFFF8FAFC)      // #F8FAFC Teks Utama Putih Tulang
val TextWhitePrimary = TextBoneWhite
val TextBlueGrey = Color(0xFFA1A1AA)       // #A1A1AA Teks Sekunder Kontras
val SlateBorder = Color(0xFF334155)        // #334155 Border Normal Field/Card
val BorderDark = SlateBorder

// Gradient & Colorful Mode Tokens
val GradientIndigoDeep = Color(0xFF0F0C29)
val GradientPurpleMid = Color(0xFF302B63)
val GradientCrimsonGlow = Color(0xFF431407)
val GradientCardSurface = Color(0xFF1A1635)
val GradientSurfaceVariant = Color(0xFF28224F)
val GradientBorderColor = Color(0xFF6366F1)

val ColorfulBgStart = Color(0xFF0D0620)
val ColorfulBgMid = Color(0xFF1B0E3B)
val ColorfulBgEnd = Color(0xFF092234)
val ColorfulCardSurface = Color(0xFF191233)
val ColorfulSurfaceVariant = Color(0xFF2A1E4D)
val ColorfulNeonPink = Color(0xFFFF2E93)
val ColorfulNeonCyan = Color(0xFF00F5D4)
val ColorfulNeonPurple = Color(0xFFA855F7)
val ColorfulNeonYellow = Color(0xFFFACC15)
val ColorfulNeonGreen = Color(0xFF10B981)

// Backward-compatible tokens mapped to Dark / Vibrant Accents
val GenZIndigoPrimary = CyberOrangePrimary
val GenZIndigoVariant = CyberOrangeDark
val GenZIndigoLight = CyberOrangeLight
val GenZIndigoContainer = Color(0xFF1E293B)
val OnGenZIndigoContainer = TextBoneWhite

val EmeraldPrimary = CyberOrangePrimary
val EmeraldPrimaryVariant = CyberOrangeDark
val EmeraldPrimaryLight = CyberOrangeLight
val EmeraldContainer = Color(0xFF3B1206)
val OnEmeraldContainer = TextBoneWhite

val GoldAccent = Color(0xFFF59E0B)
val GoldDark = Color(0xFFD97706)
val GoldContainer = Color(0xFF451A03)
val OnGoldContainer = TextBoneWhite

val GenZPurple = Color(0xFFA855F7)
val GenZPurpleContainer = Color(0xFF2E1065)
val GenZPink = Color(0xFFEC4899)
val GenZPinkContainer = Color(0xFF500724)
val GenZCyan = Color(0xFF06B6D4)
val GenZCyanContainer = Color(0xFF083344)
val GenZSky = Color(0xFF38BDF8)
val GenZFuchsia = Color(0xFFD946EF)

val DanaBlue = Color(0xFF0EA5E9)
val DanaBlueDark = Color(0xFF0284C7)
val DanaBlueContainer = Color(0xFF0C2D48)

val LightBackground = DeepNavyBackground
val LightSurface = SlateCardSurface
val LightSurfaceVariant = SlateSurfaceVariant
val TextPrimary = TextBoneWhite
val TextSecondary = TextBlueGrey
val TextTertiary = Color(0xFFCBD5E1)
val BorderLight = SlateBorder

val StatusSuccess = CyberOrangePrimary
val StatusSuccessContainer = Color(0xFF3B1206)
val StatusWarning = GoldAccent
val StatusWarningContainer = Color(0xFF451A03)
val StatusError = Color(0xFFEF4444)
val StatusErrorContainer = Color(0xFF450A0A)
val StatusInfo = Color(0xFF38BDF8)
val StatusInfoContainer = Color(0xFF0C2D48)

val StatusDeductedGreen = ColorfulNeonGreen
val StatusDeductedGreenContainer = Color(0xFF064E3B)
val StatusPendingOrange = CyberOrangePrimary
val StatusPendingOrangeContainer = Color(0xFF431407)

val GenZPrimary = CyberOrangePrimary
val GenZSecondary = CyberOrangeDark
val GenZSecondaryContainer = Color(0xFF1E293B)
val GenZSuccess = StatusSuccess

val EmeraldDarkPrimary = CyberOrangePrimary
val EmeraldDarkContainer = EmeraldContainer
val GoldDarkAccent = GoldAccent
val DarkBackground = DeepNavyBackground
val DarkSurface = SlateCardSurface
val DarkSurfaceVariant = SlateSurfaceVariant
val DarkTextPrimary = TextBoneWhite
val DarkTextSecondary = TextBlueGrey

val PesantrenGreen = CyberOrangePrimary
val PesantrenGreenLight = CyberOrangeLight
val PesantrenGold = GoldAccent
val PesantrenGoldLight = Color(0xFF27272A)
val PesantrenBackground = PitchBlackBackground
val PesantrenSurface = PitchBlackSurface
val PesantrenDarkBackground = PitchBlackBackground
val PesantrenDarkSurface = PitchBlackSurface
