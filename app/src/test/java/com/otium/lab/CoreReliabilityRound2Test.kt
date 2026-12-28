package com.otium.lab

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.unit.IntSize
import androidx.test.core.app.ApplicationProvider
import com.otium.lab.core.database.BackupManager
import com.otium.lab.core.database.OtiumDbHelper
import com.otium.lab.pdf.model.PdfTextSpan
import com.otium.lab.pdf.text.PdfColumnLayoutAnalyzer
import com.otium.lab.pdf.text.PdfSearchEngine
import com.otium.lab.pdf.text.PdfTextCacheStore
import com.otium.lab.pdf.util.PdfMarginCropper
import com.otium.lab.pdf.util.PdfViewportTileMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
class CoreReliabilityRound2Test {

    @Test
    fun searchMatchesTokenHandlesArabicDiacriticsAndRejectsPunctuationNoise() {
        assertTrue(PdfSearchEngine.matchesToken("«الكِتَابُ»", "كتاب", null))
        assertTrue(PdfSearchEngine.matchesToken("الـمكتبة.", "مكتبة", null))
        assertFalse(PdfSearchEngine.matchesToken(".", "كتاب مفيد", "كتاب مفيد."))
        assertFalse(PdfSearchEngine.matchesToken("-", "alpha-beta", "alpha-beta"))
    }

    @Test
    fun columnLayoutAnalyzerPreservesFullWidthHeaderFooterAndIntraLineOrder() {
        val header = PdfTextSpan("TITLE", pageIndex = 0, normLeft = 0.1f, normTop = 0.04f, normRight = 0.9f, normBottom = 0.08f)
        val footer = PdfTextSpan("FOOTER", pageIndex = 0, normLeft = 0.1f, normTop = 0.92f, normRight = 0.9f, normBottom = 0.96f)
        val leftSpans = listOf(
            // Slight normTop jitter on same visual line
            PdfTextSpan("L1B", pageIndex = 0, normLeft = 0.28f, normTop = 0.200f, normRight = 0.42f, normBottom = 0.23f),
            PdfTextSpan("L1A", pageIndex = 0, normLeft = 0.10f, normTop = 0.203f, normRight = 0.25f, normBottom = 0.23f)
        ) + (2..11).map { idx ->
            val top = 0.24f + idx * 0.055f
            PdfTextSpan("L$idx", pageIndex = 0, normLeft = 0.10f, normTop = top, normRight = 0.42f, normBottom = top + 0.03f)
        }
        val rightSpans = (1..12).map { idx ->
            val top = 0.20f + (idx - 1) * 0.055f
            PdfTextSpan("R$idx", pageIndex = 0, normLeft = 0.58f, normTop = top, normRight = 0.90f, normBottom = top + 0.03f)
        }
        val ordered = PdfColumnLayoutAnalyzer.orderSpansReadingOrder(
            listOf(footer, rightSpans[1], leftSpans[0], leftSpans[1], rightSpans[0], header) +
                leftSpans.drop(2) + rightSpans.drop(2),
            isRtlDocument = false
        )
        assertEquals("TITLE", ordered.first().text)
        assertEquals("FOOTER", ordered.last().text)
        assertEquals(listOf("TITLE", "L1A", "L1B"), ordered.take(3).map { it.text })
    }

    @Test
    fun textCacheStoreUpdatesFtsAtomicallyAndSanitizesOperators() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val store = PdfTextCacheStore(context)
        store.clearAll()

        val uri = Uri.parse("file:///round2_fts_test.pdf")
        store.putPageText(uri, 1, "الفيزياء الحديثة black and white c++ foo.bar")
        store.putPageText(uri, 1, "الكيمياء العضوية black and white c++ foo.bar")

        assertTrue(store.searchFts("الفيزياء", uri = uri).isEmpty())
        assertEquals(1, store.searchFts("الكيمياء", uri = uri).size)

        // Operators and special punctuation must not crash or trigger syntax errors.
        assertEquals(1, store.searchFts("black and white", uri = uri).size)
        store.searchFts("c++ foo.bar \"quoted\" OR NOT AND", uri = uri)
        assertTrue(store.searchFts("AND OR NOT", uri = uri).isEmpty())
    }

    @Test
    fun backupManagerSkipsBlankUriChildrenAndContainsZipTraversal() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val helper = OtiumDbHelper.getInstance(context)
        val json = """
            {
              "version": 1,
              "documents": [],
              "highlights": [{"id": "blank-hl", "uri_string": "", "page_index": 0, "text": "x"}],
              "bookmarks": [{"id": "blank-bm", "uri_string": "", "page_index": 0}],
              "ink_strokes": [{"id": "blank-ink", "uri_string": "", "page_index": 0}]
            }
        """.trimIndent()
        assertEquals(0, BackupManager.importFromJson(helper, json))

        val db = helper.readableDatabase
        db.rawQuery("SELECT COUNT(*) FROM ${OtiumDbHelper.TABLE_HIGHLIGHTS} WHERE ${OtiumDbHelper.COL_HL_ID} = 'blank-hl'", null).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(0, c.getInt(0))
        }

        val zipFile = File.createTempFile("otium_zipslip_", ".zip")
        val escapedFile = File(context.filesDir, "../escaped_round2.pdf")
        try {
            ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                zos.putNextEntry(ZipEntry("imported/../../escaped_round2.pdf"))
                zos.write("bad".toByteArray())
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("backup.json"))
                zos.write("""{"version":1,"documents":[],"highlights":[],"bookmarks":[],"ink_strokes":[]}""".toByteArray())
                zos.closeEntry()
            }
            val result = BackupManager.importFromUri(context, Uri.fromFile(zipFile))
            assertTrue(result.isSuccess)
            assertFalse(escapedFile.exists())
        } finally {
            zipFile.delete()
            File(File(context.filesDir, "imported"), "escaped_round2.pdf").delete()
        }
    }

    @Test
    fun viewportTileMathAndMarginCropperRejectInvalidInputs() {
        assertNull(PdfViewportTileMath.computeVisiblePageRegion(Float.NaN, 0f, 0f, IntSize(1080, 1920)))
        assertNull(PdfViewportTileMath.computeVisiblePageRegion(2f, Float.POSITIVE_INFINITY, 0f, IntSize(1080, 1920)))

        val recycled = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)
        recycled.recycle()
        val rect = PdfMarginCropper.computeContentBounds(recycled)
        assertEquals(0f, rect.left, 0.0001f)
        assertEquals(1f, rect.right, 0.0001f)
    }

    @Test
    fun backupManagerRejectsZipWithoutManifestAndBeamClientHandlesBadUri() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val zipFile = File.createTempFile("otium_nomanifest_", ".zip")
        try {
            ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                zos.putNextEntry(ZipEntry("imported/only_pdf.pdf"))
                zos.write("%PDF-1.4".toByteArray())
                zos.closeEntry()
            }
            assertTrue(BackupManager.importFromUri(context, Uri.fromFile(zipFile)).isFailure)
        } finally {
            zipFile.delete()
            File(File(context.filesDir, "imported"), "only_pdf.pdf").delete()
        }

        val client = com.otium.lab.beam.BeamClient()
        client.connect("not-a-valid-uri://:::")
        assertFalse(client.connected.value)
        client.disconnect()
    }
}
