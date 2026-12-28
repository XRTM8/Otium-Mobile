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

// 1. Light Theme (ZOETX-inspired Minimal Monochrome White)
val OtiumLightPalette = lightColorScheme(
    primary = Color(0xFF0A0A0A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFEBECEF),
    onPrimaryContainer = Color(0xFF0A0A0A),
    secondary = Color(0xFF2B2D33),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF0F1F4),
    onSecondaryContainer = Color(0xFF0A0A0A),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF0A0A0A),
    surface = Color(0xFFF7F7F8),
    onSurface = Color(0xFF0A0A0A),
    surfaceVariant = Color(0xFFEEEEF0),
    onSurfaceVariant = Color(0xFF636366),
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F7F8),
    surfaceContainer = Color(0xFFEEEEF0),
    surfaceContainerHigh = Color(0xFFE4E4E7),
    surfaceContainerHighest = Color(0xFFDADADE),
    outline = Color(0xFFDFDFE3),
    outlineVariant = Color(0xFFEBEBEF),
    inverseSurface = Color(0xFF121212),
    inverseOnSurface = Color(0xFFF5F5F5),
    error = Color(0xFFD92D20),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE4E2),
    onErrorContainer = Color(0xFF7A271A),
    scrim = Color(0x66000000)
)

// 2. Cream Theme (Warm Minimal Book Paper)
val OtiumCreamPalette = lightColorScheme(
    primary = Color(0xFF231815),
    onPrimary = Color(0xFFFBF7EE),
    primaryContainer = Color(0xFFEBE1D0),
    onPrimaryContainer = Color(0xFF231815),
    secondary = Color(0xFF4A3B31),
    onSecondary = Color(0xFFFBF7EE),
    secondaryContainer = Color(0xFFEBE1D0),
    onSecondaryContainer = Color(0xFF231815),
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
    outline = Color(0xFFD9CDB8),
    outlineVariant = Color(0xFFE6DCC8),
    inverseSurface = Color(0xFF231815),
    inverseOnSurface = Color(0xFFFBF7EE),
    error = Color(0xFFB42318),
    onError = Color(0xFFFBF7EE),
    errorContainer = Color(0xFFF6E0D6),
    onErrorContainer = Color(0xFF6B1E17),
    scrim = Color(0x66231815)
)

// 3. AMOLED Theme (ZOETX-inspired Pure #000000 OLED + Crisp Monochrome Borders)
val OtiumAmoledPalette = darkColorScheme(
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF1E1E1E),
    onPrimaryContainer = Color(0xFFF5F5F5),
    secondary = Color(0xFFE0E0E0),
    onSecondary = Color(0xFF000000),
    secondaryContainer = Color(0xFF161616),
    onSecondaryContainer = Color(0xFFF5F5F5),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF5F5F5),
    surface = Color(0xFF0A0A0A),
    onSurface = Color(0xFFF5F5F5),
    surfaceVariant = Color(0xFF161616),
    onSurfaceVariant = Color(0xFF8E8E93),
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0A0A0A),
    surfaceContainer = Color(0xFF121212),
    surfaceContainerHigh = Color(0xFF1A1A1A),
    surfaceContainerHighest = Color(0xFF222222),
    outline = Color(0xFF2A2A2A),
    outlineVariant = Color(0xFF222222),
    inverseSurface = Color(0xFFF5F5F5),
    inverseOnSurface = Color(0xFF0A0A0A),
    error = Color(0xFFFF453A),
    onError = Color(0xFF000000),
    errorContainer = Color(0xFF3D1412),
    onErrorContainer = Color(0xFFFFB4AB),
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
    val err by animateColorAsState(error, spec, label = "error")
    val onErr by animateColorAsState(onError, spec, label = "onError")
    val errCont by animateColorAsState(errorContainer, spec, label = "errorContainer")
    val onErrCont by animateColorAsState(onErrorContainer, spec, label = "onErrorContainer")
    val scrm by animateColorAsState(scrim, spec, label = "scrim")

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
        inverseOnSurface = invOnSurf,
        error = err,
        onError = onErr,
        errorContainer = errCont,
        onErrorContainer = onErrCont,
        scrim = scrm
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
