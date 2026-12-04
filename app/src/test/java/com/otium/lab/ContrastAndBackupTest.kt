package com.otium.lab

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.otium.lab.core.database.BackupManager
import com.otium.lab.core.database.OtiumDbHelper
import com.otium.lab.library.DocumentStore
import com.otium.lab.pdf.model.NormalizedRect
import com.otium.lab.pdf.model.PageColorMode
import com.otium.lab.pdf.model.PdfHighlight
import com.otium.lab.pdf.model.buildPageColorMatrix
import com.otium.lab.pdf.store.AnnotationStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ContrastAndBackupTest {

    @Test
    fun buildPageColorMatrixReturnsNullForDefaultOriginal() {
        assertNull(buildPageColorMatrix(PageColorMode.ORIGINAL, 1.0f))
    }

    @Test
    fun buildPageColorMatrixAppliesContrastBoost() {
        val mat = buildPageColorMatrix(PageColorMode.ORIGINAL, 1.5f)
        assertNotNull(mat)
        assertEquals(1.5f, mat!!.values[0], 0.01f)
        assertEquals(1.5f, mat.values[6], 0.01f)
        assertEquals(1.5f, mat.values[12], 0.01f)

        val amoledContrast = buildPageColorMatrix(PageColorMode.AMOLED_BLACK, 1.4f)
        assertNotNull(amoledContrast)
        assertEquals(-1.4f, amoledContrast!!.values[0], 0.01f)
    }

    @Test
    fun documentPreferencesPersistContrastAndLockPanAndBackupRoundTrips() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbHelper = OtiumDbHelper.getInstance(context)
        val docStore = DocumentStore(context)
        val annotationStore = AnnotationStore(context)

        val testUri = Uri.parse("content://com.otium.lab.test/doc_backup_1.pdf")
        docStore.addOrUpdateDocument(testUri, "Backup Test PDF", isScanned = true, page = 4, total = 10)
        docStore.updateDocumentPreferences(
            uri = testUri,
            colorMode = PageColorMode.AMOLED_BLACK.name,
            contrastLevel = 1.45f,
            lockHorizontalPan = true
        )
        annotationStore.saveHighlight(
            testUri,
            PdfHighlight(
                pageIndex = 3,
                text = "Important definition",
                colorArgb = 0xFF22C55EL,
                bounds = listOf(NormalizedRect(0.1f, 0.2f, 0.8f, 0.25f)),
                note = "Exam note"
            )
        )

        val stored = docStore.getDocument(testUri)
        assertNotNull(stored)
        assertEquals(1.45f, stored!!.contrastLevel, 0.01f)
        assertTrue(stored.lockHorizontalPan)

        val backupJson = BackupManager.exportToJson(dbHelper)
        assertTrue(backupJson.contains("Backup Test PDF"))
        assertTrue(backupJson.contains("Important definition"))

        docStore.deleteDocument(stored)
        assertNull(docStore.getDocument(testUri))

        val restoredCount = BackupManager.importFromJson(dbHelper, backupJson)
        assertTrue(restoredCount >= 1)

        val restoredDoc = docStore.getDocument(testUri)
        assertNotNull(restoredDoc)
        assertEquals(1.45f, restoredDoc!!.contrastLevel, 0.01f)
        assertTrue(restoredDoc.lockHorizontalPan)

        val restoredHighlights = annotationStore.getAllHighlights(testUri)
        assertEquals(1, restoredHighlights.size)
        assertEquals("Exam note", restoredHighlights.first().note)
    }
}
