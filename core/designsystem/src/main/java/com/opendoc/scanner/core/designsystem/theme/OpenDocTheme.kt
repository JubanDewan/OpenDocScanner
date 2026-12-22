package com.opendoc.scanner.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

val LocalOpenDocColors = staticCompositionLocalOf { OpenDocLightColors }
val LocalOpenDocDimens = staticCompositionLocalOf { OpenDocDimens() }

private val MaterialLightScheme = lightColorScheme(
    primary = OpenDocLightColors.brandPrimary,
    onPrimary = OpenDocLightColors.onBrandPrimary,
    primaryContainer = OpenDocLightColors.brandContainer,
    onPrimaryContainer = OpenDocLightColors.onBrandContainer,
    secondary = OpenDocLightColors.accentFocal,
    onSecondary = OpenDocLightColors.onAccentFocal,
    secondaryContainer = OpenDocLightColors.accentContainer,
    onSecondaryContainer = OpenDocLightColors.onSurface,
    background = OpenDocLightColors.surfaceCanvas,
    onBackground = OpenDocLightColors.onSurface,
    surface = OpenDocLightColors.surfaceCard,
    onSurface = OpenDocLightColors.onSurface,
    surfaceVariant = OpenDocLightColors.surfaceElevated,
    onSurfaceVariant = OpenDocLightColors.onSurfaceMuted,
    outline = OpenDocLightColors.outlineSubtle,
    outlineVariant = OpenDocLightColors.outlineStrong,
    error = OpenDocLightColors.statusDanger,
    onError = OpenDocPrimitiveColors.Paper50,
    errorContainer = OpenDocLightColors.statusDangerContainer,
    onErrorContainer = OpenDocLightColors.statusDanger
)

private val MaterialDarkScheme = darkColorScheme(
    primary = OpenDocDarkColors.brandPrimary,
    onPrimary = OpenDocDarkColors.onBrandPrimary,
    primaryContainer = OpenDocDarkColors.brandContainer,
    onPrimaryContainer = OpenDocDarkColors.onBrandContainer,
    secondary = OpenDocDarkColors.accentFocal,
    onSecondary = OpenDocDarkColors.onAccentFocal,
    secondaryContainer = OpenDocDarkColors.accentContainer,
    onSecondaryContainer = OpenDocDarkColors.onSurface,
    background = OpenDocDarkColors.surfaceCanvas,
    onBackground = OpenDocDarkColors.onSurface,
    surface = OpenDocDarkColors.surfaceCard,
    onSurface = OpenDocDarkColors.onSurface,
    surfaceVariant = OpenDocDarkColors.surfaceElevated,
    onSurfaceVariant = OpenDocDarkColors.onSurfaceMuted,
    outline = OpenDocDarkColors.outlineSubtle,
    outlineVariant = OpenDocDarkColors.outlineStrong,
    error = OpenDocDarkColors.statusDanger,
    onError = OpenDocPrimitiveColors.Ink950,
    errorContainer = OpenDocDarkColors.statusDangerContainer,
    onErrorContainer = OpenDocDarkColors.statusDanger
)

private val OpenDocShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

object OpenDocTheme {
    val colors: OpenDocColors
        @Composable get() = LocalOpenDocColors.current

    val dimens: OpenDocDimens
        @Composable get() = LocalOpenDocDimens.current
}

@Composable
fun OpenDocScannerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) OpenDocDarkColors else OpenDocLightColors
    val materialScheme = if (darkTheme) MaterialDarkScheme else MaterialLightScheme

    CompositionLocalProvider(
        LocalOpenDocColors provides colors,
        LocalOpenDocDimens provides OpenDocDimens()
    ) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = OpenDocTypography,
            shapes = OpenDocShapes,
            content = content
        )
    }
}
