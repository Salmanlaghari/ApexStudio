package com.apexstudio.app.ai.mediapipe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class MediaPipeCreateGuardTest {

    @Test
    fun `create passes through successful result`() {
        val result = MediaPipeCreateGuard.create("Test label") { 42 }
        assertEquals(42, result)
    }

    @Test
    fun `create wraps ExceptionInInitializerError in IllegalStateException`() {
        val original = ExceptionInInitializerError(RuntimeException("Graph clinit failed"))
        val thrown = assertThrows(IllegalStateException::class.java) {
            MediaPipeCreateGuard.create("Background removal") { throw original }
        }
        assertTrue(thrown.message!!.startsWith("Background removal could not start on this phone."))
        assertTrue(thrown.message!!.contains("ExceptionInInitializerError"))
        assertSame(original, thrown.cause)
    }

    @Test
    fun `create wraps NoClassDefFoundError in IllegalStateException`() {
        val original = NoClassDefFoundError("com.google.mediapipe.framework.Graph")
        val thrown = assertThrows(IllegalStateException::class.java) {
            MediaPipeCreateGuard.create("Face landmarker") { throw original }
        }
        assertTrue(thrown.message!!.startsWith("Face landmarker could not start on this phone."))
        assertTrue(thrown.message!!.contains("NoClassDefFoundError"))
        assertSame(original, thrown.cause)
    }

    @Test
    fun `create propagates non LinkageError throwables unchanged`() {
        val original = OutOfMemoryError("boom")
        val thrown = assertThrows(OutOfMemoryError::class.java) {
            MediaPipeCreateGuard.create("Background removal") { throw original }
        }
        assertSame(original, thrown)
    }
}
