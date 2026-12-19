package com.apexstudio.app.data.stabilization

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class StabilizationCacheTest {

    private class FakeParser(private val samples: List<GyroSample>?) : GyroTrackParser {
        var invocations = 0
        override fun parse(source: ByteSource, isActive: () -> Boolean): List<GyroSample>? {
            invocations++
            return samples
        }
    }

    private val movingSamples = (0 until 100).map { i ->
        GyroSample(i * 10_000L, 0f, 0f, if (i < 50) 6f else -6f)
    }

    @Test
    fun prepareTransitionsToAvailableAndCachesPath() = runBlocking {
        StabilizationCache.clearForTest()
        val parser = FakeParser(movingSamples)
        StabilizationCache.prepare("c1", "src", parser) { InMemoryByteSource(ByteArray(8)) }
        assertEquals(
            StabilizationAvailability.AVAILABLE,
            StabilizationCache.availability("c1", "src")
        )
        assertNotNull(StabilizationCache.trackFor("c1", "src", 0.5f))
        // Second prepare is a no-op: parser not invoked again.
        StabilizationCache.prepare("c1", "src", parser) { InMemoryByteSource(ByteArray(8)) }
        assertEquals(1, parser.invocations)
        StabilizationCache.clearForTest()
    }

    @Test
    fun prepareWithNoGyroTransitionsToNoGyro() = runBlocking {
        StabilizationCache.clearForTest()
        StabilizationCache.prepare("c2", "src", FakeParser(null)) { InMemoryByteSource(ByteArray(8)) }
        assertEquals(
            StabilizationAvailability.NO_GYRO,
            StabilizationCache.availability("c2", "src")
        )
        assertNull(StabilizationCache.trackFor("c2", "src", 0.5f))
        StabilizationCache.clearForTest()
    }

    @Test
    fun sourceKeyMismatchReadsAsUnknown() = runBlocking {
        StabilizationCache.clearForTest()
        StabilizationCache.prepare("c3", "srcA", FakeParser(movingSamples)) {
            InMemoryByteSource(ByteArray(8))
        }
        assertEquals(
            StabilizationAvailability.UNKNOWN,
            StabilizationCache.availability("c3", "srcB")
        )
        assertNull(StabilizationCache.trackFor("c3", "srcB", 0.5f))
        StabilizationCache.clearForTest()
    }

    @Test
    fun noGyroFallsBackToSoftwareMotion() = runBlocking {
        StabilizationCache.clearForTest()
        val motionPath = (0 until 21).map { i ->
            MotionPathPoint(i * 100L, if (i % 2 == 0) 0.03f else -0.03f, 0f)
        }
        StabilizationCache.prepare(
            "c5", "src", FakeParser(null),
            sourceProvider = { InMemoryByteSource(ByteArray(8)) },
            softwareFallback = { motionPath }
        )
        assertEquals(
            StabilizationAvailability.AVAILABLE,
            StabilizationCache.availability("c5", "src")
        )
        assertEquals(
            StabilizationMode.SOFTWARE,
            StabilizationCache.modeFor("c5", "src")
        )
        assertNotNull(StabilizationCache.trackFor("c5", "src", 0.5f))
        StabilizationCache.clearForTest()
    }

    @Test
    fun softwareFallbackFailureStaysNoGyro() = runBlocking {
        StabilizationCache.clearForTest()
        StabilizationCache.prepare(
            "c6", "src", FakeParser(null),
            sourceProvider = { InMemoryByteSource(ByteArray(8)) },
            softwareFallback = { null }
        )
        assertEquals(
            StabilizationAvailability.NO_GYRO,
            StabilizationCache.availability("c6", "src")
        )
        assertNull(StabilizationCache.trackFor("c6", "src", 0.5f))
        StabilizationCache.clearForTest()
    }

    @Test
    fun missingSourceTransitionsToNoGyro() = runBlocking {
        StabilizationCache.clearForTest()
        StabilizationCache.prepare("c4", "src", FakeParser(movingSamples)) { null }
        assertEquals(
            StabilizationAvailability.NO_GYRO,
            StabilizationCache.availability("c4", "src")
        )
        StabilizationCache.clearForTest()
    }
}
