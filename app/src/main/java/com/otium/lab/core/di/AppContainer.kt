package com.otium.lab.core.di

import android.content.Context
import com.otium.lab.library.DocumentStore
import com.otium.lab.pdf.store.AnnotationStore
import com.otium.lab.ui.theme.ThemePreferences
import com.otium.lab.update.UpdateManager

/**
 * Lightweight manual dependency container scoped to the Application lifecycle.
 * Keeps APK footprint minimal while guaranteeing single instances for stores,
 * preferences, and network update clients.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val documentStore: DocumentStore by lazy { DocumentStore(appContext) }
    val annotationStore: AnnotationStore by lazy { AnnotationStore(appContext) }
    val themePreferences: ThemePreferences by lazy { ThemePreferences(appContext) }
    val updateManager: UpdateManager by lazy { UpdateManager(appContext) }
}
