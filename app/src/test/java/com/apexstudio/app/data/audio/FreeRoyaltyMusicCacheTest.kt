package com.apexstudio.app.data.audio

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Prince, 21 Dec 2026: "Could not prepare template / Not a
 * RIFF/WAVE file" — a corrupt cache file must regenerate, never
 * be trusted on size alone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FreeRoyaltyMusicCacheTest {

    @Test
    fun `corrupt cached wav is rejected and regenerated as RIFF WAVE`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // Last track: ExampleRobolectricTest uses CATALOG[0] in parallel.
        val track = FreeRoyaltyMusic.CATALOG.last()
        val cache = File(context.cacheDir, "royalty_${track.id}.wav")
        cache.writeBytes(ByteArray(6000) { 0x41 })
        assertFalse(FreeRoyaltyMusic.isValidWav(cache, track))

        val regenerated = FreeRoyaltyMusic.getTrackFile(context, track)
        assertTrue(FreeRoyaltyMusic.isValidWav(regenerated, track))
        assertEquals(FreeRoyaltyMusic.expectedWavBytes(track), regenerated.length())
        val header = regenerated.inputStream().use { it.readBytes().copyOf(12) }
        assertEquals("RIFF", String(header, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(header, 8, 12, Charsets.US_ASCII))
    }
}
