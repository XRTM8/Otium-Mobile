package com.otium.lab.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.otium.lab.IncomingPdfRequest
import com.otium.lab.R
import com.otium.lab.core.extensions.appContainer
import com.otium.lab.core.extensions.findActivity
import com.otium.lab.library.LibraryScreen
import com.otium.lab.library.LibraryViewModel
import com.otium.lab.pdf.PdfViewerScreen
import com.otium.lab.pdf.text.PdfTextExtractor
import com.otium.lab.ui.components.AppDestination
import com.otium.lab.ui.components.AppNavigationShell
import com.otium.lab.ui.settings.SettingsViewModel
import com.otium.lab.ui.theme.OtiumShapes
import com.otium.lab.ui.theme.OtiumTypography
import com.otium.lab.ui.theme.animated
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

private class LocalizedContextWrapper(
    base: Context,
    private val localizedResources: Resources
) : ContextWrapper(base) {
    override fun getResources(): Resources = localizedResources
    override fun getAssets(): AssetManager = localizedResources.assets
}

@Composable
fun OtiumApp(incomingRequest: IncomingPdfRequest? = null) {
    val baseContext = LocalContext.current
    val baseConfig = LocalConfiguration.current
    val view = LocalView.current
    val container = remember(baseContext) { baseContext.appContainer() }
    val documentStore = container.documentStore
    val themePreferences = container.themePreferences

    val appLanguage = themePreferences.appLanguage.value
    val effectiveLocale = remember(appLanguage, baseConfig) {
        val tag = appLanguage.languageTag
        if (tag != null) Locale(tag) else Resources.getSystem().configuration.locales[0]
    }
    val isRtl = effectiveLocale.language.equals("ar", ignoreCase = true)
    val localizedConfig = remember(baseConfig, effectiveLocale) {
        Configuration(baseConfig).apply {
            setLocale(effectiveLocale)
            setLayoutDirection(effectiveLocale)
        }
    }
    val localizedContext = remember(baseContext, localizedConfig) {
        val res = baseContext.createConfigurationContext(localizedConfig).resources
        LocalizedContextWrapper(baseContext, res)
    }

    var currentDestination by remember { mutableStateOf(AppDestination.LIBRARY) }
    var activePdfUri by remember { mutableStateOf<Uri?>(null) }
    var activePdfTitle by remember { mutableStateOf("") }
    var lastBackPressedTime by remember { mutableLongStateOf(0L) }
    val currentTheme = themePreferences.currentTheme.value

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            container.updateManager.cleanupStaleUpdateApk()
            PdfTextExtractor.cleanupStaleStreamCache(baseContext)
        }
    }

    if (!view.isInEditMode) {
        SideEffect {
            val window = baseContext.findActivity()?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = currentTheme.isLightAppearance
            insetsController.isAppearanceLightNavigationBars = currentTheme.isLightAppearance
        }
    }

    LaunchedEffect(incomingRequest?.requestId) {
        if (incomingRequest != null) {
            val (finalUri, resolvedTitle) = withContext(Dispatchers.IO) {
                documentStore.importExternalAndSave(incomingRequest.uri, incomingRequest.title)
            }
            activePdfTitle = resolvedTitle
            activePdfUri = finalUri
        }
    }

    BackHandler(enabled = activePdfUri != null) { activePdfUri = null }
    BackHandler(enabled = activePdfUri == null && currentDestination == AppDestination.SETTINGS) {
        currentDestination = AppDestination.LIBRARY
    }
    BackHandler(enabled = activePdfUri == null && currentDestination == AppDestination.LIBRARY) {
        val now = System.currentTimeMillis()
        if (now - lastBackPressedTime < 2000L) (baseContext.findActivity() as? Activity)?.finish()
        else {
            lastBackPressedTime = now
            Toast.makeText(localizedContext, localizedContext.getString(R.string.exit_prompt), Toast.LENGTH_SHORT).show()
        }
    }

    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedConfig,
        LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    ) {
        val libraryViewModel: LibraryViewModel = viewModel(
            factory = LibraryViewModel.Factory(documentStore)
        )
        val settingsViewModel: SettingsViewModel = viewModel(
            factory = SettingsViewModel.Factory(documentStore, container.updateManager, themePreferences)
        )

        MaterialTheme(
            colorScheme = themePreferences.getColorScheme().animated(),
            typography = OtiumTypography,
            shapes = OtiumShapes
        ) {
            Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                AnimatedContent(
                    targetState = activePdfUri,
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                    label = "root_pdf_transition"
                ) { pdfUri ->
                    if (pdfUri != null) {
                        PdfViewerScreen(
                            uri = pdfUri,
                            title = activePdfTitle,
                            themePreferences = themePreferences,
                            onClose = { activePdfUri = null }
                        )
                    } else {
                        val isLandscape = localizedConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
                        AppNavigationShell(
                            currentDestination = currentDestination,
                            isLandscape = isLandscape,
                            onSelectDestination = { currentDestination = it }
                        ) {
                            AnimatedContent(
                                targetState = currentDestination,
                                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                                label = "destination_transition"
                            ) { destination ->
                                when (destination) {
                                    AppDestination.LIBRARY -> LibraryScreen(
                                        viewModel = libraryViewModel,
                                        isLandscape = isLandscape,
                                        onOpenSettings = { currentDestination = AppDestination.SETTINGS },
                                        onOpenPdf = { uri, title ->
                                            activePdfTitle = title
                                            activePdfUri = uri
                                        }
                                    )
                                    AppDestination.SETTINGS -> SettingsScreen(
                                        viewModel = settingsViewModel,
                                        themePreferences = themePreferences,
                                        isLandscape = isLandscape,
                                        onBack = { currentDestination = AppDestination.LIBRARY }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
