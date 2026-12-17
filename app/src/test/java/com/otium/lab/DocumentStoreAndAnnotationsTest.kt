package com.otium.lab

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.otium.lab.pdf.model.NormalizedRect
import com.otium.lab.pdf.model.PdfHighlight
import com.otium.lab.pdf.store.AnnotationStore
import com.otium.lab.library.DocumentStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class DocumentStoreAndAnnotationsTest {

    private lateinit var context: Context
    private lateinit var documentStore: DocumentStore
    private lateinit var annotationStore: AnnotationStore

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        documentStore = DocumentStore(context)
        annotationStore = AnnotationStore(context)
    }

    @Test
    fun renameScannedDocumentMigratesHighlightsAndHandlesCollisions() {
        val scansDir = File(context.filesDir, "scans").apply { mkdirs() }
        val fileA = File(scansDir, "scan_alpha.pdf").apply { writeText("%PDF-1.4\n") }
        val fileB = File(scansDir, "target_name.pdf").apply { writeText("%PDF-1.4\n") }
        val uriA = Uri.fromFile(fileA)

        documentStore.addOrUpdateDocument(uriA, "scan_alpha", isScanned = true, page = 3, total = 10)
        annotationStore.saveHighlight(
            uriA,
            PdfHighlight(
                id = "hl-1",
                pageIndex = 2,
                text = "اقتباس تجريبي",
                colorArgb = 0xFFFACC15L,
                bounds = listOf(NormalizedRect(0.1f, 0.2f, 0.5f, 0.25f))
            )
        )

        val docsBefore = documentStore.getDocuments()
        val storedA = docsBefore.first { it.uriString == uriA.toString() }
        documentStore.updateFolder(uriA, "كتب_مختارة")
        assertEquals("كتب_مختارة", documentStore.getDocuments().first { it.uriString == uriA.toString() }.folder)

        // Rename to an already existing filename -> should auto-disambiguate & migrate highlights
        assertTrue(documentStore.renameDocument(storedA, "target_name"))

        val docsAfter = documentStore.getDocuments()
        val renamedDoc = docsAfter.first { it.title == "target_name" && it.uriString != Uri.fromFile(fileB).toString() }
        assertTrue(File(renamedDoc.uri.path!!).exists())
        assertFalse(fileA.exists())
        assertEquals(3, renamedDoc.lastPage)
        assertEquals(10, renamedDoc.totalPages)

        val migratedHighlights = annotationStore.getAllHighlights(renamedDoc.uri)
        assertEquals(1, migratedHighlights.size)
        assertEquals("اقتباس تجريبي", migratedHighlights.first().text)
        assertTrue(annotationStore.getAllHighlights(uriA).isEmpty())

        // Delete removes document, file, and highlights
        assertTrue(documentStore.deleteDocument(renamedDoc))
        assertFalse(File(renamedDoc.uri.path!!).exists())
        assertTrue(annotationStore.getAllHighlights(renamedDoc.uri).isEmpty())
    }

    @Test
    fun cacheUsageExcludesPermanentScansAndPreservesScannedFlag() {
        val scansDir = File(context.filesDir, "scans").apply { mkdirs() }
        val permanentPdf = File(scansDir, "permanent_scan.pdf").apply { writeBytes(ByteArray(4096)) }
        val tempCacheFile = File(context.cacheDir, "temp_thumb.jpg").apply { writeBytes(ByteArray(512)) }
        val uri = Uri.fromFile(permanentPdf)

        documentStore.addOrUpdateDocument(uri, "permanent_scan", isScanned = true, page = 2, total = 8)
        // Re-opening without explicit isScanned=true must not wipe existing isScanned flag
        documentStore.addOrUpdateDocument(uri, "permanent_scan", isScanned = false)
        assertTrue(documentStore.getDocuments().first { it.uriString == uri.toString() }.isScanned)

        val cacheBefore = documentStore.getCacheUsageBytes()
        assertTrue(cacheBefore >= 512L)
        assertTrue(documentStore.getStorageUsageBytes() >= cacheBefore + 4096L)

        documentStore.clearTemporaryCache()
        assertFalse(tempCacheFile.exists())
        assertEquals(0L, documentStore.getCacheUsageBytes())
        assertTrue(permanentPdf.exists())
    }

    @Test
    fun highlightNotesBookmarksAndHighlightCountWorkEndToEnd() {
        val scansDir = File(context.filesDir, "scans").apply { mkdirs() }
        val file = File(scansDir, "study_notes.pdf").apply { writeText("%PDF-1.4\n") }
        val uri = Uri.fromFile(file)

        documentStore.addOrUpdateDocument(uri, "study_notes", isScanned = true, page = 1, total = 20)
        annotationStore.saveHighlight(
            uri,
            PdfHighlight(
                id = "hl-note-1",
                pageIndex = 4,
                text = "تعريف مهم",
                colorArgb = 0xFFFACC15L,
                bounds = listOf(NormalizedRect(0.1f, 0.2f, 0.6f, 0.24f)),
                note = "يرد في الاختبار النهائي"
            )
        )

        val loadedHl = annotationStore.getAllHighlights(uri).first()
        assertEquals("يرد في الاختبار النهائي", loadedHl.note)
        assertEquals(1, documentStore.getDocuments().first { it.uriString == uri.toString() }.highlightCount)

        assertTrue(annotationStore.toggleBookmark(uri, pageIndex = 6, label = "الفصل الثاني"))
        assertEquals(1, annotationStore.getBookmarks(uri).size)
        assertEquals("الفصل الثاني", annotationStore.getBookmarks(uri).first().label)
        assertFalse(annotationStore.toggleBookmark(uri, pageIndex = 6))
        assertTrue(annotationStore.getBookmarks(uri).isEmpty())

        assertTrue(documentStore.deleteDocument(documentStore.getDocuments().first { it.uriString == uri.toString() }))
    }

    @Test
    fun relinkAndPerDocumentPreferencesPersistCleanly() {
        val scansDir = File(context.filesDir, "scans").apply { mkdirs() }
        val oldFile = File(scansDir, "old_book.pdf").apply { writeText("%PDF-1.4\n") }
        val newFile = File(scansDir, "new_book.pdf").apply { writeText("%PDF-1.4\n") }
        val oldUri = Uri.fromFile(oldFile)
        val newUri = Uri.fromFile(newFile)

        assertFalse(documentStore.isDocumentSaved(oldUri))
        documentStore.addOrUpdateDocument(oldUri, "Old Book", isScanned = false, page = 12, total = 50)
        assertTrue(documentStore.isDocumentSaved(oldUri))
        documentStore.updateDocumentPreferences(oldUri, readingLayout = "HORIZONTAL", colorMode = "SEPIA")

        annotationStore.saveHighlight(
            oldUri,
            PdfHighlight(
                id = "hl-relink",
                pageIndex = 3,
                text = "سطر محفوظ",
                colorArgb = 0xFFFACC15L,
                bounds = listOf(NormalizedRect(0.1f, 0.1f, 0.4f, 0.15f))
            )
        )
        annotationStore.toggleBookmark(oldUri, pageIndex = 11, label = "مرجع")

        val (relinkedUri, _) = documentStore.relinkDocument(oldUri, newUri, "New Book")
        assertEquals(newUri, relinkedUri)
        assertFalse(documentStore.isDocumentSaved(oldUri))
        assertTrue(documentStore.isDocumentSaved(newUri))

        val doc = documentStore.getDocument(newUri)!!
        assertEquals(12, doc.lastPage)
        assertEquals(50, doc.totalPages)
        assertEquals("HORIZONTAL", doc.readingLayout)
        assertEquals("SEPIA", doc.colorMode)
        assertEquals(1, annotationStore.getAllHighlights(newUri).size)
        assertEquals(1, annotationStore.getBookmarks(newUri).size)
        assertTrue(annotationStore.getAllHighlights(oldUri).isEmpty())
    }

    @Test
    fun nullHorizontalRtlDoesNotViolateNotNullConstraint() {
        val file = File(context.filesDir, "null_rtl_test.pdf").apply { writeText("%PDF-1.4\n") }
        val uri = Uri.fromFile(file)
        documentStore.addOrUpdateDocument(uri, "Null RTL Book", isScanned = false, page = 1, total = 10)
        val doc = documentStore.getDocument(uri)
        assertNotNull(doc)
        assertNull(doc!!.horizontalRtl)

        val renamed = documentStore.renameDocument(doc, "Renamed Null RTL")
        assertTrue(renamed)
        val renamedDoc = documentStore.getDocuments().firstOrNull { it.title == "Renamed Null RTL" }
        assertNotNull(renamedDoc)
        assertNull(renamedDoc!!.horizontalRtl)
    }
}
