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
                    cs.setFont(PDType1Font.HELVETICA, 14f)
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
            host.start(preferredPort = 0)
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
            host.start(preferredPort = 0)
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
                    cs.setFont(org.apache.pdfbox.pdmodel.font.PDType1Font.HELVETICA, 12f)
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
        } finally {
            DesktopPdfRenderer.evictDocument(pdfFile.absolutePath)
            pdfFile.delete()
        }
    }
}
