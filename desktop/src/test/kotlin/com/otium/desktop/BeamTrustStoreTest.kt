package com.otium.desktop

import com.otium.desktop.beam.BeamTrustStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BeamTrustStoreTest {

    @Test
    fun issuesPersistsVerifiesAndRevokesTokens() {
        val storeFile = File.createTempFile("otium_beam_trust_test_", ".json")
        storeFile.delete()
        try {
            val store = BeamTrustStore(storeFile)
            val token = store.issueToken("phone-1", "Pixel 9")
            assertTrue(token.length >= 32)
            assertEquals(1, store.count())
            assertTrue(store.verifyToken("phone-1", token))
            assertFalse(store.verifyToken("phone-1", "wrong-token"))
            assertFalse(store.verifyToken("phone-2", token))

            // Reload from disk and verify hash persistence (raw token is never stored).
            val reloaded = BeamTrustStore(storeFile)
            assertEquals(1, reloaded.count())
            assertTrue(reloaded.verifyToken("phone-1", token))
            assertFalse(storeFile.readText(Charsets.UTF_8).contains(token))

            reloaded.clearAll()
            assertEquals(0, reloaded.count())
            assertFalse(reloaded.verifyToken("phone-1", token))
        } finally {
            storeFile.delete()
        }
    }
}
