package com.otium.lab.ui.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import com.otium.lab.R
import com.otium.shared.theme.OtiumAmoledPalette
import com.otium.shared.theme.OtiumCreamPalette
import com.otium.shared.theme.OtiumLightPalette

enum class AppThemeMode(
    @StringRes val labelResId: Int,
    val isLightAppearance: Boolean
) {
    LIGHT(R.string.theme_light, true),
    CREAM(R.string.theme_cream, true),
    AMOLED(R.string.theme_amoled, false)
}

enum class AppLanguageMode(
    @StringRes val labelResId: Int,
    val languageTag: String?
) {
    SYSTEM(R.string.lang_system, null),
    ARABIC(R.string.lang_arabic, "ar"),
    ENGLISH(R.string.lang_english, "en")
}

// Shared design palettes sourced from :shared-design
val LightPalette: ColorScheme = OtiumLightPalette
val CreamPalette: ColorScheme = OtiumCreamPalette
val AmoledPalette: ColorScheme = OtiumAmoledPalette

@Composable
fun ColorScheme.animated(): ColorScheme {
    val animSpec = tween<Color>(durationMillis = 260)
    val aPrimary by animateColorAsState(primary, animSpec, label = "primary")
    val aOnPrimary by animateColorAsState(onPrimary, animSpec, label = "onPrimary")
    val aPrimaryContainer by animateColorAsState(primaryContainer, animSpec, label = "primaryContainer")
    val aOnPrimaryContainer by animateColorAsState(onPrimaryContainer, animSpec, label = "onPrimaryContainer")
    val aSecondary by animateColorAsState(secondary, animSpec, label = "secondary")
    val aSecondaryContainer by animateColorAsState(secondaryContainer, animSpec, label = "secondaryContainer")
    val aOnSecondaryContainer by animateColorAsState(onSecondaryContainer, animSpec, label = "onSecondaryContainer")
    val aBackground by animateColorAsState(background, animSpec, label = "background")
    val aOnBackground by animateColorAsState(onBackground, animSpec, label = "onBackground")
    val aSurface by animateColorAsState(surface, animSpec, label = "surface")
    val aOnSurface by animateColorAsState(onSurface, animSpec, label = "onSurface")
    val aSurfaceVariant by animateColorAsState(surfaceVariant, animSpec, label = "surfaceVariant")
    val aOnSurfaceVariant by animateColorAsState(onSurfaceVariant, animSpec, label = "onSurfaceVariant")
    val aSurfaceContainerLowest by animateColorAsState(surfaceContainerLowest, animSpec, label = "surfaceContainerLowest")
    val aSurfaceContainerLow by animateColorAsState(surfaceContainerLow, animSpec, label = "surfaceContainerLow")
    val aSurfaceContainer by animateColorAsState(surfaceContainer, animSpec, label = "surfaceContainer")
    val aSurfaceContainerHigh by animateColorAsState(surfaceContainerHigh, animSpec, label = "surfaceContainerHigh")
    val aSurfaceContainerHighest by animateColorAsState(surfaceContainerHighest, animSpec, label = "surfaceContainerHighest")
    val aError by animateColorAsState(error, animSpec, label = "error")
    val aOnError by animateColorAsState(onError, animSpec, label = "onError")
    val aErrorContainer by animateColorAsState(errorContainer, animSpec, label = "errorContainer")
    val aOnErrorContainer by animateColorAsState(onErrorContainer, animSpec, label = "onErrorContainer")
    val aInverseSurface by animateColorAsState(inverseSurface, animSpec, label = "inverseSurface")
    val aInverseOnSurface by animateColorAsState(inverseOnSurface, animSpec, label = "inverseOnSurface")
    val aScrim by animateColorAsState(scrim, animSpec, label = "scrim")
    val aOutline by animateColorAsState(outline, animSpec, label = "outline")
    val aOutlineVariant by animateColorAsState(outlineVariant, animSpec, label = "outlineVariant")

    return copy(
        primary = aPrimary,
        onPrimary = aOnPrimary,
        primaryContainer = aPrimaryContainer,
        onPrimaryContainer = aOnPrimaryContainer,
        secondary = aSecondary,
        secondaryContainer = aSecondaryContainer,
        onSecondaryContainer = aOnSecondaryContainer,
        background = aBackground,
        onBackground = aOnBackground,
        surface = aSurface,
        onSurface = aOnSurface,
        surfaceVariant = aSurfaceVariant,
        onSurfaceVariant = aOnSurfaceVariant,
        surfaceContainerLowest = aSurfaceContainerLowest,
        surfaceContainerLow = aSurfaceContainerLow,
        surfaceContainer = aSurfaceContainer,
        surfaceContainerHigh = aSurfaceContainerHigh,
        surfaceContainerHighest = aSurfaceContainerHighest,
        error = aError,
        onError = aOnError,
        errorContainer = aErrorContainer,
        onErrorContainer = aOnErrorContainer,
        inverseSurface = aInverseSurface,
        inverseOnSurface = aInverseOnSurface,
        scrim = aScrim,
        outline = aOutline,
        outlineVariant = aOutlineVariant
    )
}

class ThemePreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("otium_theme_prefs", Context.MODE_PRIVATE)

    var currentTheme = mutableStateOf(loadTheme())
        private set

    var appLanguage = mutableStateOf(loadLanguage())
        private set

    var keepScreenOn = mutableStateOf(prefs.getBoolean("keep_screen_on", true))
        private set

    var defaultHorizontalLayout = mutableStateOf(prefs.getBoolean("default_horizontal_layout", false))
        private set

    var volumeKeysPageTurn = mutableStateOf(prefs.getBoolean("volume_keys_page_turn", false))
        private set

    var autoCheckUpdates = mutableStateOf(prefs.getBoolean("auto_check_updates", true))
        private set

    var autoImportExternalPdfs = mutableStateOf(prefs.getBoolean("auto_import_external_pdfs", false))
        private set

    var libraryGridView = mutableStateOf(prefs.getBoolean("library_grid_view", false))
        private set

    private fun loadTheme(): AppThemeMode {
        val name = prefs.getString("theme_mode", AppThemeMode.AMOLED.name)
        return try {
            AppThemeMode.valueOf(name ?: AppThemeMode.AMOLED.name)
        } catch (_: Exception) {
            AppThemeMode.AMOLED
        }
    }

    private fun loadLanguage(): AppLanguageMode {
        val name = prefs.getString("app_language", AppLanguageMode.SYSTEM.name)
        return try {
            AppLanguageMode.valueOf(name ?: AppLanguageMode.SYSTEM.name)
        } catch (_: Exception) {
            AppLanguageMode.SYSTEM
        }
    }

    fun setTheme(theme: AppThemeMode) {
        currentTheme.value = theme
        prefs.edit().putString("theme_mode", theme.name).apply()
    }

    fun setAppLanguage(language: AppLanguageMode) {
        appLanguage.value = language
        prefs.edit().putString("app_language", language.name).apply()
    }

    fun setKeepScreenOn(enabled: Boolean) {
        keepScreenOn.value = enabled
        prefs.edit().putBoolean("keep_screen_on", enabled).apply()
    }

    fun setDefaultHorizontalLayout(enabled: Boolean) {
        defaultHorizontalLayout.value = enabled
        prefs.edit().putBoolean("default_horizontal_layout", enabled).apply()
    }

    fun setVolumeKeysPageTurn(enabled: Boolean) {
        volumeKeysPageTurn.value = enabled
        prefs.edit().putBoolean("volume_keys_page_turn", enabled).apply()
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        autoCheckUpdates.value = enabled
        prefs.edit().putBoolean("auto_check_updates", enabled).apply()
    }

    fun setAutoImportExternalPdfs(enabled: Boolean) {
        autoImportExternalPdfs.value = enabled
        prefs.edit().putBoolean("auto_import_external_pdfs", enabled).apply()
    }

    fun setLibraryGridView(enabled: Boolean) {
        libraryGridView.value = enabled
        prefs.edit().putBoolean("library_grid_view", enabled).apply()
    }

    fun getColorScheme(): ColorScheme {
        return when (currentTheme.value) {
            AppThemeMode.LIGHT -> LightPalette
            AppThemeMode.CREAM -> CreamPalette
            AppThemeMode.AMOLED -> AmoledPalette
        }
    }
}
