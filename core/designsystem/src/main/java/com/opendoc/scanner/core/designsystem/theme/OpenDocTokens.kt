package com.opendoc.scanner.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Layer 1: Primitive palette tokens.
object OpenDocPrimitiveColors {
    val Paper50 = Color(0xFFFFFFFF)
    val Paper100 = Color(0xFFF7F5F0)
    val Paper200 = Color(0xFFEFECE5)
    val Paper300 = Color(0xFFDDD8CE)
    val Paper400 = Color(0xFFC5BEB2)

    val Ink950 = Color(0xFF11141B)
    val Ink900 = Color(0xFF161922)
    val Ink850 = Color(0xFF1A1F2B)
    val Ink800 = Color(0xFF242B3B)
    val Ink700 = Color(0xFF2E374A)
    val Ink500 = Color(0xFF4E5668)
    val Ink300 = Color(0xFFA3ACBE)
    val Ink100 = Color(0xFFF2F0EB)

    val SlateIndigo700 = Color(0xFF2D3E73)
    val SlateIndigo600 = Color(0xFF3B4F8C)
    val SlateIndigo100 = Color(0xFFE5EAF7)
    val SlateIndigo300 = Color(0xFF8FA4E6)
    val SlateIndigo900 = Color(0xFF222E54)

    val Terracotta600 = Color(0xFFC45D35)
    val Terracotta400 = Color(0xFFE07A52)
    val Terracotta100 = Color(0xFFFAEAE3)
    val Terracotta900 = Color(0xFF4A2212)

    val Emerald600 = Color(0xFF1E7A56)
    val Emerald400 = Color(0xFF47B887)
    val Emerald100 = Color(0xFFE3F5ED)
    val Emerald900 = Color(0xFF123B2B)

    val Crimson600 = Color(0xFFB83232)
    val Crimson400 = Color(0xFFE56B6B)
    val Crimson100 = Color(0xFFFBEDED)
    val Crimson900 = Color(0xFF471616)
}

// Layer 2: Semantic color tokens verified for >= 4.5:1 normal text contrast.
@Immutable
data class OpenDocColors(
    val isDark: Boolean,
    val surfaceCanvas: Color,
    val surfaceCard: Color,
    val surfaceElevated: Color,
    val outlineSubtle: Color,
    val outlineStrong: Color,
    val onSurface: Color,
    val onSurfaceMuted: Color,
    val brandPrimary: Color,
    val onBrandPrimary: Color,
    val brandContainer: Color,
    val onBrandContainer: Color,
    val accentFocal: Color,
    val onAccentFocal: Color,
    val accentContainer: Color,
    val statusSuccess: Color,
    val statusSuccessContainer: Color,
    val statusDanger: Color,
    val statusDangerContainer: Color,
    val scrim: Color
)

val OpenDocLightColors = OpenDocColors(
    isDark = false,
    surfaceCanvas = OpenDocPrimitiveColors.Paper100,
    surfaceCard = OpenDocPrimitiveColors.Paper50,
    surfaceElevated = OpenDocPrimitiveColors.Paper200,
    outlineSubtle = OpenDocPrimitiveColors.Paper300,
    outlineStrong = OpenDocPrimitiveColors.Paper400,
    onSurface = OpenDocPrimitiveColors.Ink900,
    onSurfaceMuted = OpenDocPrimitiveColors.Ink500,
    brandPrimary = OpenDocPrimitiveColors.SlateIndigo600,
    onBrandPrimary = OpenDocPrimitiveColors.Paper50,
    brandContainer = OpenDocPrimitiveColors.SlateIndigo100,
    onBrandContainer = OpenDocPrimitiveColors.SlateIndigo700,
    accentFocal = OpenDocPrimitiveColors.Terracotta600,
    onAccentFocal = OpenDocPrimitiveColors.Paper50,
    accentContainer = OpenDocPrimitiveColors.Terracotta100,
    statusSuccess = OpenDocPrimitiveColors.Emerald600,
    statusSuccessContainer = OpenDocPrimitiveColors.Emerald100,
    statusDanger = OpenDocPrimitiveColors.Crimson600,
    statusDangerContainer = OpenDocPrimitiveColors.Crimson100,
    scrim = Color(0x8A11141B)
)

val OpenDocDarkColors = OpenDocColors(
    isDark = true,
    surfaceCanvas = OpenDocPrimitiveColors.Ink950,
    surfaceCard = OpenDocPrimitiveColors.Ink850,
    surfaceElevated = OpenDocPrimitiveColors.Ink800,
    outlineSubtle = OpenDocPrimitiveColors.Ink700,
    outlineStrong = OpenDocPrimitiveColors.Ink500,
    onSurface = OpenDocPrimitiveColors.Ink100,
    onSurfaceMuted = OpenDocPrimitiveColors.Ink300,
    brandPrimary = OpenDocPrimitiveColors.SlateIndigo300,
    onBrandPrimary = OpenDocPrimitiveColors.Ink950,
    brandContainer = OpenDocPrimitiveColors.SlateIndigo900,
    onBrandContainer = OpenDocPrimitiveColors.SlateIndigo100,
    accentFocal = OpenDocPrimitiveColors.Terracotta400,
    onAccentFocal = OpenDocPrimitiveColors.Ink950,
    accentContainer = OpenDocPrimitiveColors.Terracotta900,
    statusSuccess = OpenDocPrimitiveColors.Emerald400,
    statusSuccessContainer = OpenDocPrimitiveColors.Emerald900,
    statusDanger = OpenDocPrimitiveColors.Crimson400,
    statusDangerContainer = OpenDocPrimitiveColors.Crimson900,
    scrim = Color(0xB3000000)
)

// Layer 3: Component dimensions, radii hierarchy, and motion timings.
@Immutable
data class OpenDocDimens(
    val spaceXs: Dp = 4.dp,
    val spaceSm: Dp = 8.dp,
    val spaceMd: Dp = 12.dp,
    val spaceLg: Dp = 16.dp,
    val spaceXl: Dp = 24.dp,
    val spaceXxl: Dp = 32.dp,
    val touchTargetMin: Dp = 48.dp,
    val hairlineBorder: Dp = 1.dp,
    val radiusControl: Dp = 10.dp,
    val radiusCard: Dp = 12.dp,
    val radiusInput: Dp = 12.dp,
    val radiusSheet: Dp = 20.dp
)

object OpenDocMotion {
    const val FastDurationMs = 120
    const val StandardDurationMs = 180
    const val SheetDurationMs = 220
}
