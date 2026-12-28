package com.otium.shared.protocol

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BeamProtocolTests {

    @Test
    fun codecRoundTripsCoreMessages() {
        val hello = BeamMessage.SessionHello("Otium Phone", BEAM_PROTOCOL_VERSION)
        assertEquals(hello, BeamCodec.decode(BeamCodec.encode(hello)))

        val page = BeamMessage.PageSync(17)
        assertEquals(page, BeamCodec.decode(BeamCodec.encode(page)))

        val docSync = BeamMessage.DocumentProgressSync(
            title = "Arabic \"Book\"",
            lastPage = 12,
            bookmarks = listOf(1, 5, 12),
            updatedAtEpochMs = 123456L
        )
        assertEquals(docSync, BeamCodec.decode(BeamCodec.encode(docSync)))

        val offer = BeamMessage.FileOffer(docId = "id-1", title = "Sample.pdf", fileSize = 4096L, lastPage = 4)
        assertEquals(offer, BeamCodec.decode(BeamCodec.encode(offer)))
    }

    @Test
    fun codecRejectsMalformedJson() {
        assertNull(BeamCodec.decode("not json"))
        assertNull(BeamCodec.decode("""{"type":"page"}"""))
        assertNull(BeamCodec.decode("""{"type":"unknown"}"""))
    }

    @Test
    fun parseBeamUriAcceptsSecureAndPlainSchemes() {
        val fp = "a".repeat(64)
        val secure = BeamSecurity.parseBeamUri("otium-beams://192.168.1.10:8765?pin=123456&fp=$fp")
        assertNotNull(secure)
        assertEquals("192.168.1.10", secure.host)
        assertEquals(8765, secure.port)
        assertEquals("123456", secure.pin)
        assertEquals(fp, secure.certFingerprintSha256)

        val plain = BeamSecurity.parseBeamUri("otium-beam://10.0.0.2:9000?pin=654321")
        assertNotNull(plain)
        assertEquals(9000, plain.port)
        assertEquals("", plain.certFingerprintSha256)
    }

    @Test
    fun parseBeamUriRejectsInvalidSchemesAndPorts() {
        assertNull(BeamSecurity.parseBeamUri("https://192.168.1.10:8765"))
        assertNull(BeamSecurity.parseBeamUri("otium-beam://192.168.1.10:99999"))
        assertNull(BeamSecurity.parseBeamUri("otium-beam://:8765"))
    }

    @Test
    fun fingerprintVerificationIsNormalizedAndLengthChecked() {
        val fp = "ab".repeat(32)
        val formatted = fp.chunked(2).joinToString(":").uppercase()
        assertTrue(BeamSecurity.matchesFingerprint(fp, formatted))
        assertFalse(BeamSecurity.matchesFingerprint("abcd", "abcd"))
        assertFalse(BeamSecurity.matchesFingerprint(fp, "cd".repeat(32)))
        assertFalse(BeamSecurity.matchesFingerprint("z".repeat(64), "z".repeat(64)))
    }

    @Test
    fun parseBeamUriStripsOptionalPathSuffix() {
        val endpoint = BeamSecurity.parseBeamUri("otium-beams://192.168.1.5:8765/beam?pin=123456")
        assertNotNull(endpoint)
        assertEquals("192.168.1.5", endpoint!!.host)
        assertEquals(8765, endpoint.port)
        assertEquals("123456", endpoint.pin)
    }

    @Test
    fun codecSanitizesNonFiniteFloatsAndRejectsDeepJsonOrBadUnicode() {
        val laser = BeamMessage.LaserMove(Float.NaN, Float.POSITIVE_INFINITY, true)
        val decodedLaser = BeamCodec.decode(BeamCodec.encode(laser)) as? BeamMessage.LaserMove
        assertNotNull(decodedLaser)
        assertEquals(0f, decodedLaser!!.x)
        assertEquals(0f, decodedLaser.y)

        val badStroke = """{"type":"stroke_add","id":"s1","page":1,"colorHex":"#000","width":2,"points":[[0.1,0.2],[1e500,0.3]]}"""
        val decodedStroke = BeamCodec.decode(badStroke) as? BeamMessage.StrokeAdd
        assertNotNull(decodedStroke)
        assertEquals(1, decodedStroke!!.points.size)

        val deep = "{".repeat(40) + "}".repeat(40)
        assertNull(BeamCodec.decode(deep))
        assertNull(BeamCodec.decode("""{"type":"hello","deviceName":"\u+001","protocolVersion":1}"""))
    }

    @Test
    fun protocolCompatibilityDetectsMatchingOlderAndNewerPeers() {
        assertEquals(BeamCompatibility.COMPATIBLE, BeamProtocolCompatibility.check(BEAM_PROTOCOL_VERSION))
        assertTrue(BeamProtocolCompatibility.isCompatible(BEAM_PROTOCOL_VERSION))

        assertEquals(BeamCompatibility.PEER_OUTDATED, BeamProtocolCompatibility.check(localVersion = 2, remoteVersion = 1))
        assertFalse(BeamProtocolCompatibility.isCompatible(localVersion = 2, remoteVersion = 1))

        assertEquals(BeamCompatibility.LOCAL_OUTDATED, BeamProtocolCompatibility.check(localVersion = 1, remoteVersion = 2))
        assertFalse(BeamProtocolCompatibility.isCompatible(localVersion = 1, remoteVersion = 2))
    }
}
