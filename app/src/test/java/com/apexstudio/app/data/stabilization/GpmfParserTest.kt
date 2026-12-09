package com.apexstudio.app.data.stabilization

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.PI

class GpmfParserTest {

    private val parser = GpmfGyroTrackParser()

    @Test
    fun parseSampleConvertsDegPerSecWithScale() {
        val payload = GpmfFixtures.gpmfSample(
            shortArrayOf(100, -200, 300, 110, -190, 290), scale = 100, unit = "deg "
        )
        val readings = parser.parseSample(payload)
        assertNotNull(readings)
        readings!!
        assertEquals(2, readings.size)
        val deg2rad = (PI / 180.0).toFloat()
        assertEquals(1f * deg2rad, readings[0].first, 1e-6f)
        assertEquals(-2f * deg2rad, readings[0].second, 1e-6f)
        assertEquals(3f * deg2rad, readings[0].third, 1e-6f)
        assertEquals(1.1f * deg2rad, readings[1].first, 1e-6f)
    }

    @Test
    fun parseSampleRadUnitSkipsConversion() {
        val payload = GpmfFixtures.gpmfSample(
            shortArrayOf(100, 0, 0), scale = 100, unit = "rad "
        )
        val readings = parser.parseSample(payload)!!
        assertEquals(1f, readings[0].first, 1e-6f)
    }

    @Test
    fun parseSampleZeroScaleReturnsNull() {
        val payload = GpmfFixtures.gpmfSample(shortArrayOf(1, 2, 3), scale = 0)
        assertNull(parser.parseSample(payload))
    }

    @Test
    fun parseSampleWithoutGyroReturnsNull() {
        val siunOnly = GpmfFixtures.klv(
            "DEVC", 0.toChar(), 0,
            GpmfFixtures.klv("STRM", 0.toChar(), 0, GpmfFixtures.klv("SIUN", 'c', 1, "deg ".toByteArray()))
        )
        assertNull(parser.parseSample(siunOnly))
    }

    @Test
    fun parseFullMp4SpreadsReadingsAcrossSampleDuration() {
        // Two MP4 samples (500 ms apart), each holding two gyro triples.
        val s0 = GpmfFixtures.gpmfSample(shortArrayOf(100, 0, 0, 100, 0, 0))
        val s1 = GpmfFixtures.gpmfSample(shortArrayOf(100, 0, 0, 100, 0, 0))
        val mp4 = GpmfFixtures.mp4WithMetadataTrack(listOf(s0, s1), delta = 500)
        val samples = parser.parse(InMemoryByteSource(mp4))
        assertNotNull(samples)
        samples!!
        assertEquals(4, samples.size)
        assertEquals(listOf(0L, 250_000L, 500_000L, 750_000L), samples.map { it.timeUs })
        val expected = (PI / 180.0).toFloat()
        for (sample in samples) assertEquals(expected, sample.xRadPerSec, 1e-6f)
    }

    @Test
    fun parseMp4WithoutGpmdReturnsNull() {
        val mp4 = GpmfFixtures.mp4WithMetadataTrack(listOf(ByteArray(8)), entryType = "avc1")
        assertNull(parser.parse(InMemoryByteSource(mp4)))
    }

    @Test
    fun cancelledParseReturnsNull() {
        val s0 = GpmfFixtures.gpmfSample(shortArrayOf(100, 0, 0, 100, 0, 0))
        val mp4 = GpmfFixtures.mp4WithMetadataTrack(listOf(s0, s0))
        assertNull(parser.parse(InMemoryByteSource(mp4)) { false })
    }
}
