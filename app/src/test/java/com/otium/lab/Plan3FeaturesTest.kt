package com.otium.lab

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.compose.ui.unit.IntSize
import androidx.test.core.app.ApplicationProvider
import com.otium.lab.library.DocumentStore
import com.otium.lab.library.util.DocumentImportHelper
import com.otium.lab.library.util.StorageCleanupHelper
import com.otium.lab.pdf.model.NormalizedPoint
import com.otium.lab.pdf.model.NormalizedRect
import com.otium.lab.pdf.model.PdfHighlight
import com.otium.lab.pdf.model.PdfInkStroke
import com.otium.lab.pdf.model.PdfTextSpan
import com.otium.lab.pdf.store.AnnotationStore
import com.otium.lab.pdf.store.InkAnnotationStore
import com.otium.lab.pdf.text.ArabicSearchMatcher
import com.otium.lab.pdf.text.PdfBackgroundIndexer
import com.otium.lab.pdf.text.PdfColumnLayoutAnalyzer
import com.otium.lab.pdf.text.PdfTextCacheStore
import com.otium.lab.pdf.util.PdfCropCoordinateMapper
import com.otium.lab.pdf.util.PdfInkEraserMath
import com.otium.lab.pdf.util.PdfMarginCropper
import com.otium.lab.pdf.util.PdfViewportTileMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class Plan3FeaturesTest {

    private lateinit var context: Context
    private lateinit var documentStore: DocumentStore
    private lateinit var annotationStore: AnnotationStore
    private lateinit var inkStore: InkAnnotationStore
    private lateinit var textCacheStore: PdfTextCacheStore

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        documentStore = DocumentStore(context)
        annotationStore = AnnotationStore(context)
        inkStore = InkAnnotationStore(context)
        textCacheStore = PdfTextCacheStore(context)
    }

    @Test
    fun marginCropperDetectsCenteredContentAndHandlesBlankPage() {
        val blank = Bitmap.createBitmap(200, 300, Bitmap.Config.ARGB_8888)
        blank.eraseColor(Color.WHITE)
        val blankBounds = PdfMarginCropper.computeContentBounds(blank)
        assertEquals(0f, blankBounds.left, 0.01f)
        assertEquals(1f, blankBounds.right, 0.01f)

        val bmp = Bitmap.createBitmap(200, 300, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        val canvas = Canvas(bmp)
        val paint = Paint().apply { color = Color.BLACK }
        canvas.drawRect(50f, 60f, 150f, 240f, paint)

        val cropped = PdfMarginCropper.computeContentBounds(bmp)
        assertTrue(cropped.left > 0.15f)
        assertTrue(cropped.top > 0.10f)
        assertTrue(cropped.right < 0.85f)
        assertTrue(cropped.bottom < 0.90f)
    }

    @Test
    fun textCacheStorePersistsAndClearsPageText() {
        val uri = Uri.parse("file:///tmp/cache_test.pdf")
        assertNull(textCacheStore.getPageText(uri, 0))
        textCacheStore.putPageText(uri, 0, "مرحبا بكم في أوتيوم")
        assertEquals("مرحبا بكم في أوتيوم", textCacheStore.getPageText(uri, 0))
        textCacheStore.clearForDocument(uri)
        assertNull(textCacheStore.getPageText(uri, 0))
    }

    @Test
    fun inkAnnotationStoreSavesDeletesAndPersistsStrokes() {
        val uri = Uri.parse("file:///tmp/ink_test.pdf")
        val stroke = PdfInkStroke(
            id = "stroke-1",
            pageIndex = 2,
            colorArgb = 0xFFEF4444L,
            strokeWidthNorm = 0.005f,
            points = listOf(NormalizedPoint(0.1f, 0.2f), NormalizedPoint(0.5f, 0.6f))
        )
        inkStore.saveStroke(uri, stroke)
        val loaded = inkStore.getAllStrokes(uri)
        assertEquals(1, loaded.size)
        assertEquals(2, loaded.first().points.size)
        assertEquals(0.5f, loaded.first().points[1].x, 0.001f)

        inkStore.deleteStroke("stroke-1")
        assertTrue(inkStore.getAllStrokes(uri).isEmpty())
    }

    @Test
    fun storageCleanupRemovesOnlyUnannotatedImportedFiles() {
        val importedDir = File(context.filesDir, "imported").apply { mkdirs() }
        val unannotatedFile = File(importedDir, "temp_doc.pdf").apply { writeBytes(ByteArray(1024)) }
        val annotatedFile = File(importedDir, "important_doc.pdf").apply { writeBytes(ByteArray(2048)) }

        val unannotatedUri = Uri.fromFile(unannotatedFile)
        val annotatedUri = Uri.fromFile(annotatedFile)

        documentStore.addOrUpdateDocument(unannotatedUri, "Temp Doc", isScanned = false)
        documentStore.addOrUpdateDocument(annotatedUri, "Important Doc", isScanned = false)
        annotationStore.saveHighlight(
            annotatedUri,
            PdfHighlight(id = "hl-keep", pageIndex = 0, text = "Keep", colorArgb = 0xFFFACC15L, bounds = emptyList())
        )

        val result = StorageCleanupHelper.cleanupUnannotatedImportedAndDeadUris(context, documentStore)
        assertTrue(result.removedFiles >= 1)
        assertFalse(unannotatedFile.exists())
        assertTrue(annotatedFile.exists())

        documentStore.deleteDocument(documentStore.getDocument(annotatedUri)!!)
    }

    @Test
    fun cropMarginsPreferencePersistsInDocumentStore() {
        val scansDir = File(context.filesDir, "scans").apply { mkdirs() }
        val f = File(scansDir, "crop_pref.pdf").apply { writeText("%PDF-1.4\n") }
        val uri = Uri.fromFile(f)

        documentStore.addOrUpdateDocument(uri, "Crop Pref", isScanned = true)
        assertFalse(documentStore.getDocument(uri)!!.cropMargins)

        documentStore.updateDocumentPreferences(uri, cropMargins = true)
        assertTrue(documentStore.getDocument(uri)!!.cropMargins)

        documentStore.deleteDocument(documentStore.getDocument(uri)!!)
    }

    @Test
    fun columnLayoutAnalyzerOrdersTwoColumnsAndBuildsParagraphs() {
        val spans = mutableListOf<PdfTextSpan>()
        // Left column (x in 0.08..0.40)
        for (i in 0 until 6) {
            val top = 0.10f + i * 0.04f
            spans.add(PdfTextSpan("L$i", 0, 0.08f, top, 0.40f, top + 0.02f, lineIndex = i, charStart = i * 3))
        }
        // Right column (x in 0.56..0.88)
        for (i in 0 until 6) {
            val top = 0.10f + i * 0.04f
            spans.add(PdfTextSpan("R$i", 0, 0.56f, top, 0.88f, top + 0.02f, lineIndex = i, charStart = 100 + i * 3))
        }

        val orderedLtr = PdfColumnLayoutAnalyzer.orderSpansReadingOrder(spans, isRtlDocument = false)
        assertEquals("L0", orderedLtr.first().text)
        assertEquals("R5", orderedLtr.last().text)

        val orderedRtl = PdfColumnLayoutAnalyzer.orderSpansReadingOrder(spans, isRtlDocument = true)
        assertEquals("R0", orderedRtl.first().text)
        assertEquals("L5", orderedRtl.last().text)

        val paragraphs = PdfColumnLayoutAnalyzer.buildReflowParagraphs(spans, isRtlDocument = false)
        assertTrue(paragraphs.size >= 2)
    }

    @Test
    fun viewportTileMathComputesBoundedRegionsAtHighZoom() {
        val viewport = IntSize(1080, 1920)
        assertNull(PdfViewportTileMath.computeVisiblePageRegion(1.2f, 0f, 0f, viewport))

        val centered = PdfViewportTileMath.computeVisiblePageRegion(2.5f, 0f, 0f, viewport)!!
        assertTrue(centered.left > 0.2f && centered.right < 0.8f)
        assertTrue(centered.top > 0.2f && centered.bottom < 0.8f)

        val pannedTopLeft = PdfViewportTileMath.computeVisiblePageRegion(3.0f, 900f, 1500f, viewport)!!
        assertTrue(pannedTopLeft.left < centered.left)
        assertTrue(pannedTopLeft.top < centered.top)
        assertTrue(pannedTopLeft.left >= 0f && pannedTopLeft.top >= 0f)
        assertTrue(pannedTopLeft.right <= 1f && pannedTopLeft.bottom <= 1f)
    }

    @Test
    fun sha256MatchingFindsExistingLibraryDocumentAndCleansOldPreviews() {
        val importedDir = File(context.filesDir, "imported").apply { mkdirs() }
        val savedPdf = File(importedDir, "my_book_hash.pdf").apply { writeBytes("%PDF-1.4\nUniqueContent123\n".toByteArray()) }
        val savedUri = Uri.fromFile(savedPdf)

        documentStore.addOrUpdateDocument(savedUri, "My Book", isScanned = false, page = 7, total = 30)
        documentStore.backfillMissingFileHashes()

        val duplicateCopy = File(context.cacheDir, "whatsapp_copy.pdf").apply { writeBytes("%PDF-1.4\nUniqueContent123\n".toByteArray()) }
        val hash = DocumentImportHelper.computeSha256(context, Uri.fromFile(duplicateCopy))!!
        val matched = documentStore.findDocumentByHash(hash)

        assertEquals(savedUri.toString(), matched?.uriString)
        assertEquals(7, matched?.lastPage)

        // Preview cache cleanup removes stale files but keeps fresh ones
        val stalePreview = File(context.cacheDir, "preview_stale.pdf").apply {
            writeBytes(ByteArray(64))
            setLastModified(System.currentTimeMillis() - 72L * 3600_000L)
        }
        val freshPreview = File(context.cacheDir, "preview_fresh.pdf").apply {
            writeBytes(ByteArray(64))
        }
        DocumentImportHelper.cleanupStalePreviewCache(context)
        assertFalse(stalePreview.exists())
        assertTrue(freshPreview.exists())

        freshPreview.delete()
        duplicateCopy.delete()
        documentStore.deleteDocument(documentStore.getDocument(savedUri)!!)
    }

    @Test
    fun cropCoordinateMapperRoundTripsInkAndHighlightsAccurately() {
        val crop = NormalizedRect(0.20f, 0.10f, 0.80f, 0.90f)
        val fullStroke = PdfInkStroke(
            pageIndex = 0,
            colorArgb = 0xFFEF4444L,
            strokeWidthNorm = 0.006f,
            points = listOf(NormalizedPoint(0.50f, 0.50f), NormalizedPoint(0.65f, 0.70f))
        )
        val displayStroke = PdfCropCoordinateMapper.mapStrokeToDisplay(fullStroke, crop)
        assertEquals(0.50f, displayStroke.points[0].x, 0.001f)
        assertEquals(0.50f, displayStroke.points[0].y, 0.001f)
        assertEquals(0.75f, displayStroke.points[1].x, 0.001f)
        assertEquals(0.75f, displayStroke.points[1].y, 0.001f)

        val roundTripped = PdfCropCoordinateMapper.mapStrokeToFull(displayStroke, crop)
        assertEquals(0.50f, roundTripped.points[0].x, 0.001f)
        assertEquals(0.65f, roundTripped.points[1].x, 0.001f)
        assertEquals(0.70f, roundTripped.points[1].y, 0.001f)
    }

    @Test
    fun renameScannedDocumentAlsoMigratesInkAndTextCache() {
        val scansDir = File(context.filesDir, "scans").apply { mkdirs() }
        val fileOld = File(scansDir, "scan_before.pdf").apply { writeText("%PDF-1.4\n") }
        val oldUri = Uri.fromFile(fileOld)

        documentStore.addOrUpdateDocument(oldUri, "scan_before", isScanned = true, page = 2, total = 5)
        inkStore.saveStroke(
            oldUri,
            PdfInkStroke(
                id = "ink-rename-1",
                pageIndex = 1,
                colorArgb = 0xFF2563EBL,
                points = listOf(NormalizedPoint(0.2f, 0.3f), NormalizedPoint(0.4f, 0.5f))
            )
        )
        textCacheStore.putPageText(oldUri, 0, "نص مخزن مؤقتاً")

        val stored = documentStore.getDocument(oldUri)!!
        assertTrue(documentStore.renameDocument(stored, "scan_after"))
        val newUri = Uri.fromFile(File(scansDir, "scan_after.pdf"))

        assertEquals(1, inkStore.getAllStrokes(newUri).size)
        assertTrue(inkStore.getAllStrokes(oldUri).isEmpty())
        assertEquals("نص مخزن مؤقتاً", textCacheStore.getPageText(newUri, 0))
        assertNull(textCacheStore.getPageText(oldUri, 0))

        documentStore.deleteDocument(documentStore.getDocument(newUri)!!)
    }

    @Test
    fun backgroundIndexerSpiralOrderCoversAllPagesFromCenter() {
        val order = PdfBackgroundIndexer.buildSpiralOrder(startPageIndex = 3, pageCount = 6)
        assertEquals(listOf(3, 4, 2, 5, 1, 0), order)
        assertTrue(PdfBackgroundIndexer.buildSpiralOrder(0, 0).isEmpty())
    }

    @Test
    fun partialInkEraserSplitsStrokeCleanlyWithoutDeletingUnrelatedSegments() {
        val stroke = PdfInkStroke(
            id = "split-1",
            pageIndex = 0,
            colorArgb = 0xFFEF4444L,
            points = listOf(
                NormalizedPoint(0.10f, 0.50f),
                NormalizedPoint(0.20f, 0.50f),
                NormalizedPoint(0.50f, 0.50f), // Erased middle point
                NormalizedPoint(0.80f, 0.50f),
                NormalizedPoint(0.90f, 0.50f)
            )
        )
        val result = PdfInkEraserMath.eraseFromStroke(stroke, eraseX = 0.50f, eraseY = 0.50f)!!
        assertEquals(2, result.size)
        assertEquals(2, result[0].points.size)
        assertEquals(2, result[1].points.size)
        assertEquals(0.10f, result[0].points[0].x, 0.001f)
        assertEquals(0.80f, result[1].points[0].x, 0.001f)
    }

    @Test
    fun pureKotlinArabicSearchMatcherHandlesDiacriticsAndStemming() {
        val text = "إِنَّ الكِتَابَ مُفِيدٌ وَالمَكْتَبَةُ كَبِيرَةٌ"
        val matches = ArabicSearchMatcher.findArabicMatches(text, "الكتاب")
        assertEquals(1, matches.size)
        assertTrue(text.substring(matches[0].startOffset, matches[0].endOffset).contains("ال"))
        assertEquals("كتاب", ArabicSearchMatcher.arabicLightStem("والكتاب"))
        assertEquals("مدرس", ArabicSearchMatcher.arabicLightStem("المدرسة"))
    }
}
