package com.apexstudio.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SliceRevealMathTest {

    private fun settings(
        enabled: Boolean = true,
        columns: Int = 9,
        durationMs: Long = 1200,
        mode: SliceRevealMode = SliceRevealMode.DROP
    ): SliceRevealSettings = SliceRevealSettings(
        enabled = enabled,
        columns = columns,
        durationMs = durationMs,
        mode = mode
    )

    private fun reveal(
        settings: SliceRevealSettings,
        columnIndex: Int,
        elapsedMs: Long
    ): Float = SliceRevealMath.columnReveal(
        settings = settings,
        columnIndex = columnIndex,
        elapsedMs = elapsedMs
    )

    @Test
    fun columnReveal_disabledReturns1f() {
        val s = settings(enabled = false)
        assertEquals(1f, reveal(s, 0, 0), 0.0001f)
        assertEquals(1f, reveal(s, 4, 600), 0.0001f)
        assertEquals(1f, reveal(s, 8, 1200), 0.0001f)
    }

    @Test
    fun columnReveal_at0msReturns0f() {
        val s = settings()
        for (i in 0 until s.columns) {
            assertEquals(0f, reveal(s, i, 0), 0.0001f)
        }
    }

    @Test
    fun columnReveal_atAndAfterDurationReturns1f() {
        val s = settings()
        for (i in 0 until s.columns) {
            assertEquals(1f, reveal(s, i, 1200), 0.0001f)
            assertEquals(1f, reveal(s, i, 1201), 0.0001f)
            assertEquals(1f, reveal(s, i, 5000), 0.0001f)
        }
    }

    @Test
    fun columnReveal_dropStaircaseFirstGreaterThanLast() {
        val s = settings(columns = 9, durationMs = 1200, mode = SliceRevealMode.DROP)
        val first = reveal(s, 0, 600)
        val last = reveal(s, 8, 600)
        assertTrue(first > last)
        assertTrue(first in 0f..1f)
        assertTrue(last in 0f..1f)
    }

    @Test
    fun columnReveal_standAllColumnsEqualAtSameTime() {
        val s = settings(columns = 9, durationMs = 1200, mode = SliceRevealMode.STAND)
        val expected = reveal(s, 0, 600)
        for (i in 0 until s.columns) {
            assertEquals(expected, reveal(s, i, 600), 0.0001f)
        }
    }

    @Test
    fun sanitized_clampsColumnsTo3To15() {
        assertEquals(3, settings(columns = 0).sanitized().columns)
        assertEquals(3, settings(columns = 1).sanitized().columns)
        assertEquals(3, settings(columns = 3).sanitized().columns)
        assertEquals(9, settings(columns = 9).sanitized().columns)
        assertEquals(15, settings(columns = 15).sanitized().columns)
        assertEquals(15, settings(columns = 16).sanitized().columns)
        assertEquals(15, settings(columns = 99).sanitized().columns)
    }

    @Test
    fun sanitized_clampsDurationTo300To4000() {
        assertEquals(300L, settings(durationMs = 0).sanitized().durationMs.toLong())
        assertEquals(300L, settings(durationMs = 100).sanitized().durationMs.toLong())
        assertEquals(300L, settings(durationMs = 300).sanitized().durationMs.toLong())
        assertEquals(1200L, settings(durationMs = 1200).sanitized().durationMs.toLong())
        assertEquals(4000L, settings(durationMs = 4000).sanitized().durationMs.toLong())
        assertEquals(4000L, settings(durationMs = 4001).sanitized().durationMs.toLong())
        assertEquals(4000L, settings(durationMs = 9999).sanitized().durationMs.toLong())
    }

    @Test
    fun overlayBlend_glIds() {
        assertEquals(5, OverlayBlend.DODGE.glId)
        assertEquals(6, OverlayBlend.DARKEN.glId)
        assertEquals(7, OverlayBlend.LIGHTEN.glId)
        assertEquals(8, OverlayBlend.HARD_LIGHT.glId)

        val ids = listOf(
            OverlayBlend.DODGE.glId,
            OverlayBlend.DARKEN.glId,
            OverlayBlend.LIGHTEN.glId,
            OverlayBlend.HARD_LIGHT.glId
        )
        assertEquals(4, ids.distinct().size)
    }
}
