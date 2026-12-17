package com.otium.lab.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.net.Uri
import android.text.TextUtils
import android.view.View
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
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
import com.otium.lab.library.util.DocumentImportHelper
import com.otium.lab.library.util.DocumentNameResolver
import com.otium.lab.library.util.StorageCleanupHelper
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
    val isRtl = TextUtils.getLayoutDirectionFromLocale(effectiveLocale) == View.LAYOUT_DIRECTION_RTL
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

    var currentDestinationName by rememberSaveable { mutableStateOf(AppDestination.LIBRARY.name) }
    val currentDestination = remember(currentDestinationName) {
        runCatching { AppDestination.valueOf(currentDestinationName) }.getOrDefault(AppDestination.LIBRARY)
    }
    var activePdfUriString by rememberSaveable { mutableStateOf<String?>(null) }
    val activePdfUri = remember(activePdfUriString) { activePdfUriString?.let { Uri.parse(it) } }
    var activePdfTitle by rememberSaveable { mutableStateOf("") }
    var openedFromExternalIntent by rememberSaveable { mutableStateOf(false) }
    var isSavedInLibrary by rememberSaveable { mutableStateOf(true) }
    var isImportingExternal by remember { mutableStateOf(false) }
    val currentTheme = themePreferences.currentTheme.value

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            container.updateManager.cleanupStaleUpdateApk()
            PdfTextExtractor.cleanupStaleStreamCache(baseContext)
            DocumentImportHelper.cleanupStalePreviewCache(baseContext)
            documentStore.backfillMissingFileHashes()
            StorageCleanupHelper.healWhatsAppDocumentTitles(baseContext, documentStore)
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
            openedFromExternalIntent = true
            isImportingExternal = true
            try {
                if (themePreferences.autoImportExternalPdfs.value) {
                    val (finalUri, resolvedTitle) = withContext(Dispatchers.IO) {
                        documentStore.importExternalAndSave(incomingRequest.uri, incomingRequest.title)
                    }
                    isSavedInLibrary = true
                    activePdfTitle = resolvedTitle
                    activePdfUriString = finalUri.toString()
                } else {
                    val (resolvedUri, resolvedTitle, saved) = withContext(Dispatchers.IO) {
                        val directDoc = documentStore.getDocument(incomingRequest.uri)
                        if (directDoc != null) {
                            Triple(directDoc.uri, directDoc.title, true)
                        } else {
                            val hash = DocumentImportHelper.computeSha256(baseContext, incomingRequest.uri)
                            val matched = if (!hash.isNullOrBlank()) documentStore.findDocumentByHash(hash) else null
                            if (matched != null) {
                                Triple(matched.uri, matched.title, true)
                            } else {
                                val previewUri = DocumentImportHelper.copyToPreviewCache(baseContext, incomingRequest.uri, hash) ?: incomingRequest.uri
                                val smartTitle = DocumentNameResolver.resolveSmartPdfTitle(baseContext, previewUri, incomingRequest.title)
                                Triple(previewUri, smartTitle, false)
                            }
                        }
                    }
                    isSavedInLibrary = saved
                    activePdfTitle = resolvedTitle
                    activePdfUriString = resolvedUri.toString()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                Toast.makeText(localizedContext, localizedContext.getString(R.string.import_failed_toast), Toast.LENGTH_SHORT).show()
            } finally {
                isImportingExternal = false
            }
        }
    }

    val closePdfViewer: () -> Unit = {
        if (openedFromExternalIntent) {
            (baseContext.findActivity() as? Activity)?.finish()
        } else {
            activePdfUriString = null
        }
    }

    BackHandler(enabled = activePdfUri != null) { closePdfViewer() }
    BackHandler(enabled = activePdfUri == null && currentDestination == AppDestination.SETTINGS) {
        currentDestinationName = AppDestination.LIBRARY.name
    }

    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedConfig,
        LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    ) {
        val libraryViewModel: LibraryViewModel = viewModel(
            factory = LibraryViewModel.Factory(documentStore, themePreferences)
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
                val viewerSessionKey = if (activePdfUri != null) {
                    if (isSavedInLibrary) "saved_${activePdfUri.toString()}" else "preview"
                } else null
                AnimatedContent(
                    targetState = viewerSessionKey != null,
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                    label = "root_pdf_transition"
                ) { isViewingPdf ->
                    val pdfUri = activePdfUri
                    if (isViewingPdf && pdfUri != null) {
                        PdfViewerScreen(
                            uri = pdfUri,
                            title = activePdfTitle,
                            themePreferences = themePreferences,
                            isSavedToLibrary = isSavedInLibrary,
                            onMarkSavedToLibrary = { newUri, newTitle ->
                                isSavedInLibrary = true
                                activePdfUriString = newUri.toString()
                                activePdfTitle = newTitle
                            },
                            onClose = closePdfViewer,
                            onOpenInLibrary = if (openedFromExternalIntent) {
                                {
                                    openedFromExternalIntent = false
                                    activePdfUriString = null
                                    currentDestinationName = AppDestination.LIBRARY.name
                                }
                            } else null
                        )
                    } else if (isImportingExternal) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = stringResource(R.string.importing_pdf),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        val isLandscape = localizedConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
                        AppNavigationShell(
                            currentDestination = currentDestination,
                            isLandscape = isLandscape,
                            onSelectDestination = { currentDestinationName = it.name }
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
                                        onOpenSettings = { currentDestinationName = AppDestination.SETTINGS.name },
                                        onOpenPdf = { uri, title ->
                                            openedFromExternalIntent = false
                                            isSavedInLibrary = true
                                            activePdfTitle = title
                                            activePdfUriString = uri.toString()
                                        }
                                    )
                                    AppDestination.SETTINGS -> SettingsScreen(
                                        viewModel = settingsViewModel,
                                        themePreferences = themePreferences,
                                        isLandscape = isLandscape,
                                        onBack = { currentDestinationName = AppDestination.LIBRARY.name }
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
