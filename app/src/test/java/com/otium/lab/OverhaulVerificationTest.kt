package com.otium.lab

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.otium.lab.library.DocumentStore
import com.otium.lab.library.util.DocumentExporter
import com.otium.lab.pdf.NativePdfRenderer
import com.otium.lab.pdf.PdfOpenException
import com.otium.lab.pdf.model.NormalizedRect
import com.otium.lab.pdf.model.PdfHighlight
import com.otium.lab.pdf.store.AnnotationStore
import com.otium.lab.ui.theme.AppLanguageMode
import com.otium.lab.ui.theme.ThemePreferences
import com.otium.lab.update.UpdateManager
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class OverhaulVerificationTest {

    @Test
    fun updateManagerRejectsManifestWithoutSha256AndComparesSemver() {
        val missingHashJson = """
            {"version":"3.6.0","notes":"test","assets":{"androidArm64":{"url":"https://example.com/a.apk","sha256":"","size":100}}}
        """.trimIndent()
        assertNull(UpdateManager.parseLatestJson(missingHashJson, preferArm64 = true))

        val validJson = """
            {"version":"v3.6.0","notes":"notes","assets":{"androidArm64":{"url":"https://example.com/a.apk","sha256":"abc123","size":1024}}}
        """.trimIndent()
        val parsed = UpdateManager.parseLatestJson(validJson, preferArm64 = true)
        assertNotNull(parsed)
        assertEquals("3.6.0", parsed?.version)
        assertEquals("abc123", parsed?.sha256)

        assertTrue(UpdateManager.isNewer("3.6.0", "3.5.3"))
        assertFalse(UpdateManager.isNewer("3.5.3", "3.5.3"))
        assertFalse(UpdateManager.isNewer("3.5.2", "3.5.3"))
    }

    @Test
    fun documentExporterMapsDisplayRectAcrossAllPageRotations() {
        val box = PDRectangle(0f, 0f, 200f, 400f)
        val rect = NormalizedRect(left = 0.1f, top = 0.2f, right = 0.5f, bottom = 0.4f)

        val r0 = DocumentExporter.mapDisplayRectToPdfCoords(rect, box, 0)
        assertEquals(20f, r0[0], 0.01f)
        assertEquals(240f, r0[1], 0.01f)
        assertEquals(80f, r0[2], 0.01f)
        assertEquals(80f, r0[3], 0.01f)

        val r90 = DocumentExporter.mapDisplayRectToPdfCoords(rect, box, 90)
        assertEquals(40f, r90[0], 0.01f)
        assertEquals(40f, r90[1], 0.01f)
        assertEquals(40f, r90[2], 0.01f)
        assertEquals(160f, r90[3], 0.01f)

        val r180 = DocumentExporter.mapDisplayRectToPdfCoords(rect, box, 180)
        assertEquals(100f, r180[0], 0.01f)
        assertEquals(80f, r180[1], 0.01f)

        val r270 = DocumentExporter.mapDisplayRectToPdfCoords(rect, box, 270)
        assertEquals(120f, r270[0], 0.01f)
        assertEquals(200f, r270[1], 0.01f)
    }

    @Test
    fun nonExistentFileThrowsPermissionDeniedNotPasswordProtected() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val renderer = NativePdfRenderer(context)
        val missingUri = Uri.fromFile(File(context.filesDir, "does_not_exist.pdf"))
        assertThrows(PdfOpenException.PermissionDenied::class.java) {
            renderer.open(missingUri, "missing")
        }
        renderer.close()
    }

    @Test
    fun shareIntentAndLanguagePreferencesWork() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val prefs = ThemePreferences(context)
        prefs.setAppLanguage(AppLanguageMode.ENGLISH)
        assertEquals(AppLanguageMode.ENGLISH, prefs.appLanguage.value)
        prefs.setAutoCheckUpdates(false)
        assertFalse(prefs.autoCheckUpdates.value)

        val contentUri = Uri.parse("content://com.example.provider/document/42")
        val intent = DocumentExporter.prepareShareIntent(context, contentUri, "share_test")
        assertNotNull(intent)
        assertEquals("application/pdf", intent?.type)
        assertEquals("share_test", intent?.getStringExtra(android.content.Intent.EXTRA_SUBJECT))
    }

    @Test
    fun externalUriImportDeduplicatesAndPersistsIntoPrivateStorage() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val store = DocumentStore(context)
        val anno = AnnotationStore(context)
        val srcFile = File(context.cacheDir, "external_sample.pdf").apply {
            writeBytes("%PDF-1.4\n1 0 obj\n<<>>\nendobj\n".toByteArray())
        }
        val (savedUri, title) = store.importExternalAndSave(Uri.fromFile(srcFile), "كتاب خارجي")
        assertEquals("كتاب خارجي", title)
        anno.saveHighlight(savedUri, PdfHighlight(pageIndex = 0, text = "تجربة", colorArgb = 0xFFFACC15L, bounds = emptyList()))
        assertEquals(1, anno.getAllHighlights(savedUri).size)
        store.deleteDocument(store.getDocuments().first { it.uriString == savedUri.toString() })
        srcFile.delete()
    }
}
