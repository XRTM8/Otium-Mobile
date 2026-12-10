package com.otium.shared.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class OtiumThemeMode(val isLightAppearance: Boolean) {
    LIGHT(true),
    CREAM(true),
    AMOLED(false)
}

enum class OtiumLanguageMode(val languageTag: String) {
    ARABIC("ar"),
    ENGLISH("en")
}

// 1. Light Theme (AMOLED White Palette + Deep Royal Burgundy #72142B)
val OtiumLightPalette = lightColorScheme(
    primary = Color(0xFF72142B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF4DCE2),
    onPrimaryContainer = Color(0xFF4A0B1B),
    secondary = Color(0xFF8B1538),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFECEEF2),
    onSecondaryContainer = Color(0xFF72142B),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF0F1014),
    surface = Color(0xFFF6F7F9),
    onSurface = Color(0xFF0F1014),
    surfaceVariant = Color(0xFFECEEF2),
    onSurfaceVariant = Color(0xFF5A606E),
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F7F9),
    surfaceContainer = Color(0xFFECEEF2),
    surfaceContainerHigh = Color(0xFFDFE2E8),
    surfaceContainerHighest = Color(0xFFD5D9E1),
    outline = Color(0x2E000000),
    outlineVariant = Color(0x1F000000),
    inverseSurface = Color(0xFF14151B),
    inverseOnSurface = Color(0xFFF5F6F8)
)

// 2. Cream Theme (Warm Book Paper + Deep Royal Burgundy #72142B)
val OtiumCreamPalette = lightColorScheme(
    primary = Color(0xFF72142B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF3D5DC),
    onPrimaryContainer = Color(0xFF4A0B1B),
    secondary = Color(0xFF8B1538),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEBE1D0),
    onSecondaryContainer = Color(0xFF72142B),
    background = Color(0xFFFBF7EE),
    onBackground = Color(0xFF231815),
    surface = Color(0xFFF4ECE0),
    onSurface = Color(0xFF231815),
    surfaceVariant = Color(0xFFE9DEC9),
    onSurfaceVariant = Color(0xFF6B5B49),
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Color(0xFFFDFBF5),
    surfaceContainerLow = Color(0xFFF4ECE0),
    surfaceContainer = Color(0xFFEBE1D0),
    surfaceContainerHigh = Color(0xFFE2D5C0),
    surfaceContainerHighest = Color(0xFFD8C9B1),
    outline = Color(0x2E000000),
    outlineVariant = Color(0x1F000000),
    inverseSurface = Color(0xFF231815),
    inverseOnSurface = Color(0xFFFBF7EE)
)

// 3. AMOLED Theme (Pure AMOLED Black #000000 + Refined Surfaces + Crisp Burgundy #B91C47)
val OtiumAmoledPalette = darkColorScheme(
    primary = Color(0xFFB91C47),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF3A0E1C),
    onPrimaryContainer = Color(0xFFF9E6EC),
    secondary = Color(0xFF9E1B42),
    onSecondary = Color(0xFFF5F6F8),
    secondaryContainer = Color(0x28B91C47),
    onSecondaryContainer = Color(0xFFF59EB4),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF3F4F6),
    surface = Color(0xFF0E0F14),
    onSurface = Color(0xFFF3F4F6),
    surfaceVariant = Color(0xFF171922),
    onSurfaceVariant = Color(0xFFA3A7B5),
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Color(0xFF07080B),
    surfaceContainerLow = Color(0xFF0E0F14),
    surfaceContainer = Color(0xFF171922),
    surfaceContainerHigh = Color(0xFF212430),
    surfaceContainerHighest = Color(0xFF2B2F3E),
    outline = Color(0x2EFFFFFF),
    outlineVariant = Color(0x18FFFFFF),
    inverseSurface = Color(0xFFE5E7EB),
    inverseOnSurface = Color(0xFF11131A),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2),
    scrim = Color(0xCC000000)
)

val OtiumShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

fun createOtiumTypography(fontFamily: FontFamily = FontFamily.Default): Typography = Typography(
    displayLarge = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 46.sp),
    displayMedium = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 40.sp),
    displaySmall = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 34.sp),
    headlineLarge = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 32.sp),
    headlineMedium = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 30.sp),
    headlineSmall = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 26.sp),
    titleLarge = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 25.sp),
    titleMedium = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 23.sp),
    titleSmall = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 15.sp)
)

@Composable
fun ColorScheme.animated(): ColorScheme {
    val spec = tween<Color>(durationMillis = 320)
    val p by animateColorAsState(primary, spec, label = "primary")
    val onP by animateColorAsState(onPrimary, spec, label = "onPrimary")
    val pC by animateColorAsState(primaryContainer, spec, label = "primaryContainer")
    val onPC by animateColorAsState(onPrimaryContainer, spec, label = "onPrimaryContainer")
    val s by animateColorAsState(secondary, spec, label = "secondary")
    val onS by animateColorAsState(onSecondary, spec, label = "onSecondary")
    val sC by animateColorAsState(secondaryContainer, spec, label = "secondaryContainer")
    val onSC by animateColorAsState(onSecondaryContainer, spec, label = "onSecondaryContainer")
    val bg by animateColorAsState(background, spec, label = "background")
    val onBg by animateColorAsState(onBackground, spec, label = "onBackground")
    val surf by animateColorAsState(surface, spec, label = "surface")
    val onSurf by animateColorAsState(onSurface, spec, label = "onSurface")
    val surfVar by animateColorAsState(surfaceVariant, spec, label = "surfaceVariant")
    val onSurfVar by animateColorAsState(onSurfaceVariant, spec, label = "onSurfaceVariant")
    val surfLow by animateColorAsState(surfaceContainerLow, spec, label = "surfaceContainerLow")
    val surfLowest by animateColorAsState(surfaceContainerLowest, spec, label = "surfaceContainerLowest")
    val surfCont by animateColorAsState(surfaceContainer, spec, label = "surfaceContainer")
    val surfHigh by animateColorAsState(surfaceContainerHigh, spec, label = "surfaceContainerHigh")
    val surfHighest by animateColorAsState(surfaceContainerHighest, spec, label = "surfaceContainerHighest")
    val out by animateColorAsState(outline, spec, label = "outline")
    val outVar by animateColorAsState(outlineVariant, spec, label = "outlineVariant")
    val invSurf by animateColorAsState(inverseSurface, spec, label = "inverseSurface")
    val invOnSurf by animateColorAsState(inverseOnSurface, spec, label = "inverseOnSurface")

    return copy(
        primary = p,
        onPrimary = onP,
        primaryContainer = pC,
        onPrimaryContainer = onPC,
        secondary = s,
        onSecondary = onS,
        secondaryContainer = sC,
        onSecondaryContainer = onSC,
        background = bg,
        onBackground = onBg,
        surface = surf,
        onSurface = onSurf,
        surfaceVariant = surfVar,
        onSurfaceVariant = onSurfVar,
        surfaceContainerLow = surfLow,
        surfaceContainerLowest = surfLowest,
        surfaceContainer = surfCont,
        surfaceContainerHigh = surfHigh,
        surfaceContainerHighest = surfHighest,
        outline = out,
        outlineVariant = outVar,
        inverseSurface = invSurf,
        inverseOnSurface = invOnSurf
    )
}

@Composable
fun OtiumTheme(
    themeMode: OtiumThemeMode,
    fontFamily: FontFamily = FontFamily.Default,
    content: @Composable () -> Unit
) {
    val targetScheme = when (themeMode) {
        OtiumThemeMode.LIGHT -> OtiumLightPalette
        OtiumThemeMode.CREAM -> OtiumCreamPalette
        OtiumThemeMode.AMOLED -> OtiumAmoledPalette
    }

    MaterialTheme(
        colorScheme = targetScheme.animated(),
        typography = createOtiumTypography(fontFamily),
        shapes = OtiumShapes,
        content = content
    )
}
