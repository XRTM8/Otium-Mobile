package com.otium.desktop

import com.otium.desktop.model.DesktopDocument
import com.otium.desktop.model.DesktopPageNote
import com.otium.desktop.pdf.DesktopPdfRenderer
import com.otium.desktop.pdf.OtiumNativeSearch
import com.otium.desktop.pdf.PdfOpenStatus
import com.otium.desktop.pdf.PdfTextPositionExtractor
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.encryption.AccessPermission
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import com.otium.desktop.store.DesktopBackupManager
import com.otium.desktop.store.DesktopLibraryStore
import com.otium.desktop.update.DesktopUpdateManager
import com.otium.shared.core.OtiumHighlightColor
import com.otium.shared.core.SharedDocumentProgress
import com.otium.shared.core.SharedLibrarySyncEngine
import kotlinx.coroutines.launch
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertNotNull
import com.otium.shared.protocol.BeamCodec
import com.otium.shared.protocol.BeamMessage
import com.otium.shared.protocol.BeamPoint
import kotlinx.coroutines.runBlocking
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopCoreTests {

    @Test
    fun versionComparisonWorksCorrectly() {
        val manager = DesktopUpdateManager()
        assertTrue(manager.isNewer("1.0.1", "1.0.0"))
        assertTrue(manager.isNewer("2.0.0", "1.9.9"))
        assertTrue(manager.isNewer("v1.2.0", "1.1.9"))
        assertFalse(manager.isNewer("1.0.0", "1.0.0"))
        assertFalse(manager.isNewer("1.0.0", "1.0.1"))
    }

    @Test
    fun documentProgressAndCompletionAreAccurate() {
        val reading = DesktopDocument(
            id = "1",
            filePath = "sample.pdf",
            title = "Sample",
            totalPages = 10,
            lastPage = 5
        )
        assertEquals(0.5f, reading.progressFraction, 0.001f)
        assertFalse(reading.isCompleted)

        val done = reading.copy(lastPage = 10)
        assertEquals(1.0f, done.progressFraction, 0.001f)
        assertTrue(done.isCompleted)
    }

    @Test
    fun arabicSearchFindsMatches() {
        val text = "هذا الكتاب مفيد جداً وكتابهم رائع"
        val count = OtiumNativeSearch.countMatches(text, "كتاب")
        assertTrue("Expected at least 1 match, got $count", count >= 1)
    }

    @Test
    fun beamProtocolRoundTripWorks() {
        val pageMsg = BeamMessage.PageSync(page = 14)
        val decodedPage = BeamCodec.decode(BeamCodec.encode(pageMsg))
        assertEquals(pageMsg, decodedPage)

        val stroke = BeamMessage.StrokeAdd(
            id = "s1",
            page = 2,
            colorHex = "#72142B",
            width = 4f,
            points = listOf(BeamPoint(0.1f, 0.2f), BeamPoint(0.5f, 0.6f))
        )
        val decodedStroke = BeamCodec.decode(BeamCodec.encode(stroke)) as? BeamMessage.StrokeAdd
        assertEquals("s1", decodedStroke?.id)
        assertEquals(2, decodedStroke?.points?.size)

        val docSync = BeamMessage.DocumentProgressSync(title = "Clean Code", lastPage = 42, bookmarks = listOf(3, 18, 42))
        val decodedSync = BeamCodec.decode(BeamCodec.encode(docSync)) as? BeamMessage.DocumentProgressSync
        assertEquals("Clean Code", decodedSync?.title)
        assertEquals(42, decodedSync?.lastPage)
        assertEquals(listOf(3, 18, 42), decodedSync?.bookmarks)
    }

    @Test
    fun backupExportAndImportMergesReadingState() = runBlocking {
        val tempFile = File.createTempFile("otium-backup-test", ".json")
        try {
            val source = listOf(
                DesktopDocument(
                    id = "1",
                    filePath = "a.pdf",
                    title = "Physics",
                    totalPages = 50,
                    lastPage = 22,
                    bookmarks = listOf(5, 19),
                    notes = listOf(DesktopPageNote("n1", 5, "Key formula"))
                )
            )
            assertTrue(DesktopBackupManager.exportToFile(tempFile, source))

            val target = listOf(
                DesktopDocument(id = "2", filePath = "b.pdf", title = "Physics", totalPages = 50, lastPage = 1)
            )
            val restored = DesktopBackupManager.importFromFile(tempFile, target)
            assertEquals(22, restored?.first()?.lastPage)
            assertEquals(listOf(5, 19), restored?.first()?.bookmarks)
            assertEquals(1, restored?.first()?.notes?.size)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun legacyLibraryJsonWithoutListsDeserializesSafely() {
        val tempPdf = File.createTempFile("legacy-doc", ".pdf")
        try {
            val legacyJson = """
                [
                  {
                    "id": "old-1",
                    "filePath": "${tempPdf.absolutePath.replace("\\", "\\\\")}",
                    "title": "Legacy PDF",
                    "totalPages": 12,
                    "lastPage": 3,
                    "lastOpenedEpochMs": 1700000000000
                  }
                ]
            """.trimIndent()
            val docs = DesktopLibraryStore().parseDocumentsJson(legacyJson)
            assertEquals(1, docs.size)
            assertEquals(emptyList<Int>(), docs.first().bookmarks)
            assertEquals(emptyList<DesktopPageNote>(), docs.first().notes)
            assertTrue(docs.first().highlights.isEmpty())
        } finally {
            tempPdf.delete()
        }
    }

    @Test
    fun realPdfWordExtractionAndPasswordUnlockWork() = runBlocking {
        val plainPdf = File.createTempFile("otium-plain", ".pdf")
        val lockedPdf = File.createTempFile("otium-locked", ".pdf")
        try {
            PDDocument().use { doc ->
                val page = PDPage()
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font(Standard14Fonts.FontName.HELVETICA), 14f)
                    cs.newLineAtOffset(72f, 700f)
                    cs.showText("Hello Otium Desktop Reader")
                    cs.endText()
                }
                doc.save(plainPdf)
            }

            val status = DesktopPdfRenderer.probeDocument(plainPdf.absolutePath)
            assertEquals(PdfOpenStatus.Ready(1), status)

            val words = PdfTextPositionExtractor.extractWords(plainPdf.absolutePath, 1)
            assertTrue("Expected extracted words, got ${words.size}", words.size >= 4)
            assertTrue(words.any { it.text.contains("Otium") })
            assertTrue(words.all { it.xFraction in 0f..1f && it.yFraction in 0f..1f })

            PDDocument().use { doc ->
                doc.addPage(PDPage())
                val policy = StandardProtectionPolicy("owner123", "secret456", AccessPermission())
                doc.protect(policy)
                doc.save(lockedPdf)
            }

            assertEquals(PdfOpenStatus.PasswordRequired, DesktopPdfRenderer.probeDocument(lockedPdf.absolutePath))
            assertEquals(PdfOpenStatus.Ready(1), DesktopPdfRenderer.probeDocument(lockedPdf.absolutePath, "secret456"))
        } finally {
            DesktopPdfRenderer.evictDocument(plainPdf.absolutePath)
            DesktopPdfRenderer.evictDocument(lockedPdf.absolutePath)
            plainPdf.delete()
            lockedPdf.delete()
        }
    }

    @Test
    fun sharedCoreSyncMergeAndHighlightColorsWork() {
        assertEquals(OtiumHighlightColor.GREEN, OtiumHighlightColor.fromHex("#81C784"))
        assertEquals(OtiumHighlightColor.YELLOW, OtiumHighlightColor.fromHex("unknown"))

        val local = SharedDocumentProgress("Book", lastPage = 10, totalPages = 100, bookmarks = listOf(2, 10), updatedAtEpochMs = 1000L)
        val remote = SharedDocumentProgress("Book", lastPage = 25, totalPages = 100, bookmarks = listOf(10, 25), updatedAtEpochMs = 2000L)
        val merged = SharedLibrarySyncEngine.mergeProgress(local, remote)
        assertEquals(25, merged.lastPage)
        assertEquals(listOf(2, 10, 25), merged.bookmarks)
        assertEquals(2000L, merged.updatedAtEpochMs)
    }

    @Test
    fun beamHostHttpUploadValidatesPinAndStreamsFile() = runBlocking<Unit> {
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO)
        val host = com.otium.desktop.beam.DesktopBeamHost(scope)
        var receivedFile: com.otium.desktop.beam.BeamReceivedFile? = null
        val collectJob = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            host.incomingFiles.collect { receivedFile = it }
        }
        try {
            host.start(preferredPort = 0, enableTls = false)
            var waitMs = 0
            while (!host.status.value.running && waitMs < 3000) {
                kotlinx.coroutines.delay(50)
                waitMs += 50
            }
            val st = host.status.value
            assertTrue(st.running)
            assertTrue(st.pin.length == 6)

            val payload = "%PDF-1.4\n%test-beam-upload\n".toByteArray(Charsets.UTF_8)
            val sha = java.security.MessageDigest.getInstance("SHA-256")
                .digest(payload).joinToString("") { "%02x".format(it) }
            val client = okhttp3.OkHttpClient()

            val badReq = okhttp3.Request.Builder()
                .url("http://127.0.0.1:${st.port}/beam/upload")
                .header("X-Beam-Pin", "000000")
                .header("X-File-Name", "test.pdf")
                .post(payload.toRequestBody(null))
                .build()
            client.newCall(badReq).execute().use { resp ->
                assertEquals(401, resp.code)
            }

            val goodReq = okhttp3.Request.Builder()
                .url("http://127.0.0.1:${st.port}/beam/upload")
                .header("X-Beam-Pin", st.pin)
                .header("X-File-Name", "../evil/test_beam.pdf")
                .header("X-File-Sha256", sha)
                .header("X-Last-Page", "7")
                .post(payload.toRequestBody(null))
                .build()
            client.newCall(goodReq).execute().use { resp ->
                assertEquals(200, resp.code)
            }

            var rxWait = 0
            while (receivedFile == null && rxWait < 2000) {
                kotlinx.coroutines.delay(50)
                rxWait += 50
            }
            val rx = receivedFile
            assertNotNull(rx)
            assertEquals(7, rx!!.lastPage)
            assertTrue(rx.file.exists())
            assertTrue(rx.file.name.startsWith("test_beam"))
            rx.file.delete()
        } finally {
            collectJob.cancel()
            host.stop()
        }
    }

    @Test
    fun beamCodecSupportsScientificNotationAndJsonEscapes() {
        val stroke = BeamMessage.StrokeAdd(
            id = "s-sci",
            page = 2,
            colorHex = "#FF0000",
            width = 1.5E-4f,
            points = listOf(BeamPoint(1.0E-5f, 2.5E-3f), BeamPoint(0.5f, 0.75f))
        )
        val encoded = BeamCodec.encode(stroke)
        val decoded = BeamCodec.decode(encoded) as? BeamMessage.StrokeAdd
        assertNotNull(decoded)
        assertEquals(1.5E-4f, decoded!!.width, 1e-7f)
        assertEquals(2, decoded.points.size)
        assertEquals(1.0E-5f, decoded.points[0].x, 1e-8f)

        val helloRaw = """{"type":"hello","deviceName":"Test\u0020PC\/1","protocolVersion":1}"""
        val hello = BeamCodec.decode(helloRaw) as? BeamMessage.SessionHello
        assertNotNull(hello)
        assertEquals("Test PC/1", hello!!.deviceName)
    }

    @Test
    fun libraryStorePreservesMissingFileEntriesWithoutDataLoss() {
        val store = DesktopLibraryStore()
        val json = """
            [
              {
                "id": "missing-1",
                "title": "Unmounted Drive Book",
                "filePath": "Z:/nonexistent_drive_otium/missing.pdf",
                "lastPage": 42,
                "totalPages": 100,
                "bookmarks": [5, 42]
              }
            ]
        """.trimIndent()
        val parsed = store.parseDocumentsJson(json)
        assertEquals(1, parsed.size)
        assertEquals("missing-1", parsed.first().id)
        assertEquals(listOf(5, 42), parsed.first().bookmarks)
    }

    @Test
    fun updateManagerRejectsBlankSha256() = runBlocking<Unit> {
        val mgr = DesktopUpdateManager()
        val states = mutableListOf<com.otium.desktop.update.DesktopUpdateState>()
        mgr.downloadUpdate(
            com.otium.desktop.update.DesktopUpdateInfo(
                version = "99.0.0",
                notes = "test",
                downloadUrl = "https://example.com/app.exe",
                sha256 = "",
                sizeBytes = 100L
            )
        ).collect { states.add(it) }
        assertTrue(states.last() is com.otium.desktop.update.DesktopUpdateState.Error)
    }

    @Test
    fun beamHostWebSocketBroadcastDownloadAndRateLimitWork() = runBlocking<Unit> {
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO)
        val host = com.otium.desktop.beam.DesktopBeamHost(scope)
        val tempPdf = File.createTempFile("otium_offer_", ".pdf").apply { writeText("%PDF-1.4\noffer\n") }
        try {
            host.start(preferredPort = 0, enableTls = false)
            var waitMs = 0
            while (!host.status.value.running && waitMs < 3000) {
                kotlinx.coroutines.delay(50)
                waitMs += 50
            }
            val st = host.status.value
            assertTrue(st.running)

            // 1. Test /beam/download
            host.offerFile("doc-offer-1", tempPdf, "Offered", 3)
            val client = okhttp3.OkHttpClient()
            val dlReq = okhttp3.Request.Builder()
                .url("http://127.0.0.1:${st.port}/beam/download?docId=doc-offer-1")
                .header("X-Beam-Pin", st.pin)
                .get()
                .build()
            client.newCall(dlReq).execute().use { resp ->
                assertEquals(200, resp.code)
                assertTrue(resp.body?.string()?.contains("offer") == true)
            }

            // 2. Test WebSocket handshake + broadcast
            val received = java.util.concurrent.CopyOnWriteArrayList<String>()
            val latch = java.util.concurrent.CountDownLatch(2)
            val wsReq = okhttp3.Request.Builder()
                .url("ws://127.0.0.1:${st.port}/?pin=${st.pin}")
                .build()
            val ws = client.newWebSocket(wsReq, object : okhttp3.WebSocketListener() {
                override fun onMessage(webSocket: okhttp3.WebSocket, text: String) {
                    received.add(text)
                    latch.countDown()
                }
            })
            kotlinx.coroutines.delay(250)
            host.broadcast(BeamMessage.PageSync(14))
            assertTrue(latch.await(3, java.util.concurrent.TimeUnit.SECONDS))
            assertTrue(received.any { BeamCodec.decode(it) is BeamMessage.SessionHello })
            assertTrue(received.any { (BeamCodec.decode(it) as? BeamMessage.PageSync)?.page == 14 })
            ws.close(1000, "done")

            // 3. Test PIN rate-limiting (5 bad attempts -> 429 on 6th)
            repeat(5) {
                val badWs = okhttp3.Request.Builder()
                    .url("http://127.0.0.1:${st.port}/?pin=000000")
                    .header("Sec-WebSocket-Key", "dGhlIHNhbXBsZSBub25jZQ==")
                    .build()
                client.newCall(badWs).execute().use { resp -> assertEquals(401, resp.code) }
            }
            val sixthWs = okhttp3.Request.Builder()
                .url("http://127.0.0.1:${st.port}/?pin=000000")
                .header("Sec-WebSocket-Key", "dGhlIHNhbXBsZSBub25jZQ==")
                .build()
            client.newCall(sixthWs).execute().use { resp -> assertEquals(429, resp.code) }
        } finally {
            tempPdf.delete()
            host.stop()
        }
    }

    @Test
    fun backupManagerRestoresNewExistingFilesOnDisk() = runBlocking<Unit> {
        val pdfFile = File.createTempFile("otium_restore_", ".pdf").apply { writeText("%PDF-1.4\n") }
        val backupFile = File.createTempFile("otium_backup_", ".json")
        try {
            val doc = DesktopDocument(id = "restore-1", title = "Restored Book", filePath = pdfFile.absolutePath, lastPage = 9, totalPages = 30)
            assertTrue(DesktopBackupManager.exportToFile(backupFile, listOf(doc)))
            val merged = DesktopBackupManager.importFromFile(backupFile, emptyList())
            assertNotNull(merged)
            assertEquals(1, merged!!.size)
            assertEquals("restore-1", merged.first().id)
            assertEquals(9, merged.first().lastPage)
        } finally {
            pdfFile.delete()
            backupFile.delete()
        }
    }

    @Test
    fun pdfRendererExtractsAndRendersAndEvictsCleanly() = runBlocking<Unit> {
        val pdfFile = File.createTempFile("otium_render_", ".pdf")
        try {
            PDDocument().use { doc ->
                val page = PDPage()
                doc.addPage(page)
                org.apache.pdfbox.pdmodel.PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font(Standard14Fonts.FontName.HELVETICA), 12f)
                    cs.newLineAtOffset(50f, 700f)
                    cs.showText("Otium Render Cache Test")
                    cs.endText()
                }
                doc.save(pdfFile)
            }
            val pagesText = DesktopPdfRenderer.extractPagesText(pdfFile.absolutePath)
            assertEquals(1, pagesText.size)
            assertTrue(pagesText.first().contains("Otium Render Cache Test"))

            val bmp = DesktopPdfRenderer.renderPage(pdfFile.absolutePath, 0, dpi = 72f)
            assertNotNull(bmp)
            assertTrue(bmp!!.width > 0 && bmp.height > 0)

            val tile = DesktopPdfRenderer.renderRegion(pdfFile.absolutePath, 0, 0f, 0f, 0.5f, 0.5f, 512)
            assertNotNull(tile)
            assertTrue(tile!!.width == 512 && tile.height >= 256)
        } finally {
            DesktopPdfRenderer.evictDocument(pdfFile.absolutePath)
            pdfFile.delete()
        }
    }

    @Test
    fun multiWordArabicStemmedSearchAndStreamingWork() = runBlocking<Unit> {
        val text = "اشتريت الكِتَابَ الجديد وقرأت في كِتَابِهِم المُفِيدِ مساءً"
        val matches = com.otium.shared.core.SharedArabicSearchMatcher.findArabicStemmedOrExactMatches(text, "الكتاب المفيد")
        assertEquals(1, matches.size)
        val matchedSlice = text.substring(matches.first().startOffset, matches.first().endOffset)
        assertTrue(matchedSlice.contains("كِتَابِهِم") && matchedSlice.contains("المُفِيدِ"))

        val pdfFile = File.createTempFile("otium_stream_", ".pdf")
        try {
            PDDocument().use { doc ->
                val p1 = PDPage()
                doc.addPage(p1)
                PDPageContentStream(doc, p1).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font(Standard14Fonts.FontName.HELVETICA), 12f)
                    cs.newLineAtOffset(50f, 700f)
                    cs.showText("First page alpha token")
                    cs.endText()
                }
                val p2 = PDPage()
                doc.addPage(p2)
                PDPageContentStream(doc, p2).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font(Standard14Fonts.FontName.HELVETICA), 12f)
                    cs.newLineAtOffset(50f, 700f)
                    cs.showText("Second page alpha token")
                    cs.endText()
                }
                doc.save(pdfFile)
            }
            val streamed = mutableListOf<com.otium.desktop.pdf.PdfSearchHit>()
            OtiumNativeSearch.searchDocumentStream(pdfFile.absolutePath, "alpha").collect { streamed.add(it) }
            assertEquals(2, streamed.size)
            assertEquals(listOf(1, 2), streamed.map { it.pageNumber })
        } finally {
            DesktopPdfRenderer.evictDocument(pdfFile.absolutePath)
            pdfFile.delete()
        }
    }

    @Test
    fun beamProtocolStrictJsonParserIgnoresEmbeddedFakeType() {
        val tricky = BeamMessage.HighlightSync(
            title = "Book \"A\"",
            page = 5,
            text = """{"type":"page","page":999}""",
            colorHex = "#FFD54F",
            note = "Quote: \"hello\"\nline2"
        )
        val encoded = BeamCodec.encode(tricky)
        val decoded = BeamCodec.decode(encoded) as? BeamMessage.HighlightSync
        assertNotNull(decoded)
        assertEquals("Book \"A\"", decoded!!.title)
        assertEquals(5, decoded.page)
        assertEquals("""{"type":"page","page":999}""", decoded.text)
        assertEquals("Quote: \"hello\"\nline2", decoded.note)
    }

    @Test
    fun pageJumpHistoryAndMarkdownExportWork() = runBlocking<Unit> {
        val history = com.otium.shared.core.PageJumpHistory(maxEntries = 10)
        assertFalse(history.canGoBack)
        history.recordJump(fromPage = 3, toPage = 42)
        history.recordJump(fromPage = 42, toPage = 80)
        assertTrue(history.canGoBack)
        assertEquals(42, history.goBack(currentPage = 80))
        assertEquals(3, history.goBack(currentPage = 42))
        assertEquals(42, history.goForward(currentPage = 3))

        val mdFile = File.createTempFile("otium_notes_", ".md")
        try {
            val doc = DesktopDocument(
                id = "md-1",
                filePath = "sample.pdf",
                title = "Arabic History",
                totalPages = 120,
                lastPage = 15,
                bookmarks = listOf(15, 3),
                notes = listOf(DesktopPageNote("n1", 15, "Important summary"))
            )
            assertTrue(DesktopBackupManager.exportDocumentMarkdown(mdFile, doc))
            val md = mdFile.readText(Charsets.UTF_8)
            assertTrue(md.contains("# Arabic History"))
            assertTrue(md.contains("p. 3, p. 15"))
            assertTrue(md.contains("**Page 15:** Important summary"))
        } finally {
            mdFile.delete()
        }
    }

    @Test
    fun desktopSqliteStorePersistsDocumentsAndSearchesArabicFts5() {
        val dbFile = File.createTempFile("otium_desktop_test_", ".db")
        try {
            val store = com.otium.desktop.store.DesktopSqliteStore(dbFile)
            val doc = DesktopDocument(
                id = "sql-1",
                filePath = "sample.pdf",
                title = "تاريخ العلوم",
                totalPages = 80,
                lastPage = 12,
                bookmarks = listOf(4, 12),
                notes = listOf(DesktopPageNote("n-sql-1", 12, "ملخص مهمة"))
            )
            store.replaceAllDocuments(listOf(doc))
            val loaded = store.loadAllDocuments()
            assertEquals(1, loaded.size)
            assertEquals("تاريخ العلوم", loaded.first().title)
            assertEquals(listOf(4, 12), loaded.first().bookmarks)
            assertEquals(1, loaded.first().notes.size)

            store.indexPageText("sql-1", 12, "هذا كِتَابٌ مُفِيدٌ في الفيزياء")
            assertTrue(store.hasIndexedPages("sql-1"))
            val hits = store.searchFts("كتاب مفيد")
            assertEquals(1, hits.size)
            assertEquals("sql-1", hits.first().docId)
            assertEquals(12, hits.first().pageNumber)

            // O(1) updateLastPage, upsertDocument, deleteDocument
            store.updateLastPage("sql-1", 25, 99999L)
            assertEquals(25, store.loadAllDocuments().first().lastPage)

            store.upsertDocument(doc.copy(id = "sql-2", title = "الكيمياء", lastPage = 3, notes = emptyList(), highlights = emptyList()))
            assertEquals(2, store.loadAllDocuments().size)

            store.deleteDocument("sql-1")
            assertFalse(store.hasIndexedPages("sql-1"))
            assertEquals(1, store.loadAllDocuments().size)
            assertEquals("sql-2", store.loadAllDocuments().first().id)
        } finally {
            dbFile.delete()
            File("${dbFile.absolutePath}-wal").delete()
            File("${dbFile.absolutePath}-shm").delete()
        }
    }

    @Test
    fun readingSessionTrackerAndColorTaggedMarkdownWork() {
        val tracker = com.otium.shared.core.ReadingSessionTracker(totalPages = 100, initialPage = 1)
        tracker.onPageVisited(1, 0L)
        tracker.onPageVisited(2, 60_000L)
        tracker.onPageVisited(3, 120_000L)
        tracker.onPageVisited(4, 180_000L)
        // Simulate 10-minute idle gap (should be ignored)
        tracker.onPageVisited(5, 780_000L)
        val snap = tracker.snapshot(currentPage = 5)
        assertEquals(180L, snap.totalReadingSeconds)
        assertEquals(4, snap.pagesRead)
        assertEquals(95, snap.pagesRemaining)
        assertTrue(snap.pagesPerHour > 70f)
        assertNotNull(snap.estimatedMinutesLeft)

        val md = com.otium.shared.core.SharedAnnotationsMarkdownExporter.exportToMarkdown(
            documentTitle = "Research Paper",
            highlights = listOf(
                com.otium.shared.core.ExportableHighlight(pageNumber = 7, text = "Core theorem", note = "Review proof", colorHex = "#81C784")
            )
        )
        assertTrue(md.contains("### Page 7 · `[Green]`"))
        assertTrue(md.contains("> Core theorem"))
        assertTrue(md.contains("**Note:** Review proof"))
    }

    @Test
    fun autoCropDetectorAndBeamSecurityPinningWork() {
        val w = 100
        val h = 100
        val pixels = ByteArray(w * h) { 255.toByte() } // all white
        for (y in 20 until 80) {
            for (x in 15 until 85) {
                pixels[y * w + x] = 20.toByte() // dark content box
            }
        }
        val crop = com.otium.shared.core.AutoCropDetector.detectContentBounds(pixels, w, h)
        assertTrue(crop.isCropped)
        assertTrue(crop.left in 0.10f..0.18f)
        assertTrue(crop.top in 0.15f..0.22f)
        assertTrue(crop.right in 0.82f..0.90f)
        assertTrue(crop.bottom in 0.78f..0.85f)

        val fp = "a".repeat(64)
        val endpoint = com.otium.shared.protocol.BeamSecurity.parseBeamUri("otium-beams://192.168.1.5:8765?pin=123456&fp=$fp")
        assertNotNull(endpoint)
        assertEquals("192.168.1.5", endpoint!!.host)
        assertEquals(8765, endpoint.port)
        assertEquals("123456", endpoint.pin)
        assertTrue(com.otium.shared.protocol.BeamSecurity.matchesFingerprint(fp, fp.uppercase()))
        assertFalse(com.otium.shared.protocol.BeamSecurity.matchesFingerprint(fp, "b".repeat(64)))
    }

    @Test
    fun detectPageCropFindsMarginsOnRealPdf() = runBlocking<Unit> {
        val pdfFile = File.createTempFile("otium_crop_", ".pdf")
        try {
            PDDocument().use { doc ->
                val page = PDPage()
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.setNonStrokingColor(0f, 0f, 0f)
                    cs.addRect(150f, 200f, 300f, 400f)
                    cs.fill()
                }
                doc.save(pdfFile)
            }
            val crop = DesktopPdfRenderer.detectPageCrop(pdfFile.absolutePath, 0)
            assertTrue("Expected real PDF margins to be cropped, got $crop", crop.isCropped)
            assertTrue(crop.left > 0.1f && crop.right < 0.9f)
        } finally {
            DesktopPdfRenderer.evictDocument(pdfFile.absolutePath)
            pdfFile.delete()
        }
    }

    @Test
    fun arabicSearchNormalizationAndStemmingParityMatchesCoreSpec() {
        val cases = listOf(
            "مُحَمَّدٌ" to "محمد",
            "الإِسْلَامُ" to "الاسلام",
            "مكتبة" to "مكتبه",
            "الصفحة ١٢٣" to "الصفحه 123",
            "كِـــتَـــابٌ" to "كتاب"
        )
        for ((raw, expected) in cases) {
            assertEquals(expected, com.otium.shared.core.SharedArabicSearchMatcher.normalizeArabicText(raw))
        }
        val stemCases = listOf(
            "الكتاب" to "كتاب",
            "والكتاب" to "كتاب",
            "بالكتاب" to "كتاب",
            "للكتاب" to "كتاب",
            "وبالكتاب" to "كتاب",
            "كتابهم" to "كتاب",
            "كتابهما" to "كتاب",
            "معلمون" to "معلم"
        )
        for ((word, expected) in stemCases) {
            assertEquals(expected, com.otium.shared.core.SharedArabicSearchMatcher.arabicLightStem(word))
        }
    }

    @Test
    fun otiumBridgeNativeLibraryIsBundledAndActive() {
        assertTrue(
            "Expected otium_bridge.dll to be bundled on classpath under win32-x86-64/otium_bridge.dll",
            OtiumNativeSearch.isNativeActive
        )
        val count = OtiumNativeSearch.countMatches("قرأت في المخوطه القديمة اليوم", "مخطوطة")
        assertEquals(1, count)
        val offsets = OtiumNativeSearch.findMatchOffsets("هذا الكتاب مفيد جداً وكتابهم رائع", "كتاب")
        assertEquals(2, offsets.size)
    }

    @Test
    fun beamHostTlsPinsValidFingerprintAndRejectsForged() = runBlocking<Unit> {
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO)
        val host = com.otium.desktop.beam.DesktopBeamHost(scope)
        val tempPdf = File.createTempFile("otium_tls_", ".pdf").apply { writeText("%PDF-1.4\ntls-ok\n") }
        try {
            host.start(preferredPort = 0, enableTls = true)
            var waitMs = 0
            while (!host.status.value.running && waitMs < 4000) {
                kotlinx.coroutines.delay(50)
                waitMs += 50
            }
            val st = host.status.value
            assertTrue(st.running)
            assertEquals(64, st.certFingerprintSha256.length)
            assertTrue(st.beamUri.startsWith("otium-beams://"))
            host.offerFile("tls-doc", tempPdf, "TLS Book", 1)

            fun pinnedClient(expectedFp: String): okhttp3.OkHttpClient {
                val tm = object : javax.net.ssl.X509TrustManager {
                    override fun checkClientTrusted(chain: Array<java.security.cert.X509Certificate>, authType: String) {}
                    override fun checkServerTrusted(chain: Array<java.security.cert.X509Certificate>, authType: String) {
                        val leaf = chain.first()
                        val actual = java.security.MessageDigest.getInstance("SHA-256")
                            .digest(leaf.encoded).joinToString("") { "%02x".format(it) }
                        if (!com.otium.shared.protocol.BeamSecurity.matchesFingerprint(expectedFp, actual)) {
                            throw java.security.cert.CertificateException("Fingerprint mismatch")
                        }
                    }
                    override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = emptyArray()
                }
                val ctx = javax.net.ssl.SSLContext.getInstance("TLS").apply {
                    init(null, arrayOf<javax.net.ssl.TrustManager>(tm), java.security.SecureRandom())
                }
                return okhttp3.OkHttpClient.Builder()
                    .sslSocketFactory(ctx.socketFactory, tm)
                    .hostnameVerifier { _, _ -> true }
                    .build()
            }

            // 1. Valid fingerprint succeeds over HTTPS
            val goodReq = okhttp3.Request.Builder()
                .url("https://127.0.0.1:${st.port}/beam/download?docId=tls-doc")
                .header("X-Beam-Pin", st.pin)
                .get()
                .build()
            pinnedClient(st.certFingerprintSha256).newCall(goodReq).execute().use { resp ->
                assertEquals(200, resp.code)
                assertTrue(resp.body?.string()?.contains("tls-ok") == true)
            }

            // 2. Forged fingerprint MUST be rejected
            val badClient = pinnedClient("0".repeat(64))
            var rejected = false
            try {
                badClient.newCall(goodReq).execute().close()
            } catch (_: javax.net.ssl.SSLHandshakeException) {
                rejected = true
            } catch (_: java.security.cert.CertificateException) {
                rejected = true
            }
            assertTrue("Expected TLS handshake with forged fingerprint to be rejected", rejected)
        } finally {
            tempPdf.delete()
            host.stop()
        }
    }
}
