package com.otium.lab.ui.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import com.otium.lab.R
import com.otium.shared.theme.OtiumAmoledPalette
import com.otium.shared.theme.OtiumCreamPalette
import com.otium.shared.theme.OtiumLightPalette
import com.otium.shared.theme.animated as sharedAnimated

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
fun ColorScheme.animated(): ColorScheme = sharedAnimated()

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
