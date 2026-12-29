package com.apexstudio.app.data.mask

import org.junit.Assert.*
import org.junit.Test

class PenMaskUtilsTest {

    @Test
    fun zeroPointsDoNotThrow() {
        assertEquals(PenMaskUtils.PenMaskMode.None, PenMaskUtils.buildPenMask(emptyList()).mode)
        assertFalse(PenMaskUtils.buildPenMask(emptyList()).hasArea)
    }

    @Test
    fun onePointIsASafeDot() {
        val r = PenMaskUtils.buildPenMask(listOf(PenMaskUtils.PenPoint(0.5f, 0.5f)))
        assertEquals(PenMaskUtils.PenMaskMode.Dot, r.mode)
        assertEquals(1, r.points.size)
        assertFalse(r.hasArea)
    }

    @Test
    fun twoPointsIsASafeLine() {
        val r = PenMaskUtils.buildPenMask(
            listOf(PenMaskUtils.PenPoint(0.2f, 0.3f), PenMaskUtils.PenPoint(0.7f, 0.8f))
        )
        assertEquals(PenMaskUtils.PenMaskMode.Line, r.mode)
        assertEquals(2, r.points.size)
        assertFalse(r.hasArea)
    }

    @Test
    fun threePointsIsASafePolygon() {
        val r = PenMaskUtils.buildPenMask(
            listOf(
                PenMaskUtils.PenPoint(0.2f, 0.2f),
                PenMaskUtils.PenPoint(0.8f, 0.2f),
                PenMaskUtils.PenPoint(0.5f, 0.8f)
            )
        )
        assertEquals(PenMaskUtils.PenMaskMode.Polygon, r.mode)
        assertEquals(3, r.points.size)
        assertTrue(r.hasArea)
    }

    @Test
    fun fourPlusPointsNormalPolygon() {
        val pts = listOf(
            PenMaskUtils.PenPoint(0.2f, 0.2f), PenMaskUtils.PenPoint(0.8f, 0.2f),
            PenMaskUtils.PenPoint(0.8f, 0.8f), PenMaskUtils.PenPoint(0.2f, 0.8f)
        )
        val r = PenMaskUtils.buildPenMask(pts)
        assertEquals(PenMaskUtils.PenMaskMode.Polygon, r.mode)
        assertEquals(4, r.points.size)
        assertTrue(r.hasArea)
    }

    @Test
    fun duplicatePointsCollapsedAndNeverThrow() {
        val pts = listOf(
            PenMaskUtils.PenPoint(0.2f, 0.2f), PenMaskUtils.PenPoint(0.2f, 0.2f),
            PenMaskUtils.PenPoint(0.8f, 0.2f), PenMaskUtils.PenPoint(0.8f, 0.2f),
            PenMaskUtils.PenPoint(0.5f, 0.8f)
        )
        val r = PenMaskUtils.buildPenMask(pts)
        // Duplicates collapsed: expected 3 unique points.
        assertEquals(3, r.points.size)
        assertTrue(r.hasArea)
    }

    @Test
    fun closedStrokeDuplicateTailDropped() {
        val pts = listOf(
            PenMaskUtils.PenPoint(0.2f, 0.2f), PenMaskUtils.PenPoint(0.8f, 0.2f),
            PenMaskUtils.PenPoint(0.5f, 0.8f), PenMaskUtils.PenPoint(0.2f, 0.2f)
        )
        val r = PenMaskUtils.buildPenMask(pts)
        assertEquals(3, r.points.size)
    }

    @Test
    fun pointsForSplineReturnsEmptyForFewerThan3() {
        assertTrue(PenMaskUtils.pointsForSpline(emptyList()).isEmpty())
        assertTrue(PenMaskUtils.pointsForSpline(listOf(PenMaskUtils.PenPoint(0.5f, 0.5f))).isEmpty())
        assertTrue(PenMaskUtils.pointsForSpline(
            listOf(PenMaskUtils.PenPoint(0.2f, 0.2f), PenMaskUtils.PenPoint(0.8f, 0.2f))
        ).isEmpty())
    }

    @Test
    fun pointsForSplineReturnsPointsForThreePlus() {
        val pts = listOf(
            PenMaskUtils.PenPoint(0.2f, 0.2f), PenMaskUtils.PenPoint(0.8f, 0.2f),
            PenMaskUtils.PenPoint(0.5f, 0.8f)
        )
        assertEquals(3, PenMaskUtils.pointsForSpline(pts).size)
    }
}
