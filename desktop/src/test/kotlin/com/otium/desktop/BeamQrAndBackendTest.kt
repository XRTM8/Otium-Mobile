package com.otium.desktop

import androidx.compose.ui.graphics.toPixelMap
import com.otium.desktop.beam.BeamQrCodeGenerator
import com.otium.desktop.pdf.DesktopPdfBackendRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BeamQrAndBackendTest {

    @Test
    fun qrCodeGeneratorProducesValidMatrixImage() {
        val uri = "otium-beams://192.168.1.42:8765?pin=123456&fp=" + "a".repeat(64)
        val bmp = BeamQrCodeGenerator.generate(uri, sizePx = 256)
        assertNotNull("QR bitmap should be generated", bmp)
        val nonNull = bmp!!
        assertEquals(256, nonNull.width)
        assertEquals(256, nonNull.height)
        val pixels = nonNull.toPixelMap()
        var dark = 0
        var light = 0
        for (y in 0 until pixels.height step 4) {
            for (x in 0 until pixels.width step 4) {
                val c = pixels[x, y]
                if (c.red < 0.5f) dark++ else light++
            }
        }
        assertTrue("QR code should contain dark modules", dark > 100)
        assertTrue("QR code should contain light background", light > 100)
    }

    @Test
    fun backendRegistryAlwaysProvidesActiveBackend() {
        assertNotNull(DesktopPdfBackendRegistry.activeBackend)
        assertTrue(DesktopPdfBackendRegistry.activeEngineLabel.isNotBlank())
    }
}
