package com.apexstudio.app.data.picker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaPickerBottomBarLogicTest {
    @Test
    fun selectionCountTapOrder() {
        val s0 = MediaPickerSelectionState()
        assertFalse(s0.canAdd)
        val s1 = s0.toggle("a").toggle("b")
        assertTrue(s1.canAdd)
        assertEquals(listOf("a", "b"), s1.orderedUris())
        assertEquals(2, s1.count)
        assertEquals(1, s1.badgeNumber("a"))
        assertEquals(2, s1.badgeNumber("b"))
    }

    @Test
    fun deselectRenumberPreservesOrder() {
        val s = MediaPickerSelectionState().toggle("a").toggle("b").toggle("c").toggle("b")
        assertEquals(listOf("a", "c"), s.orderedUris())
        assertEquals(1, s.badgeNumber("a"))
        assertEquals(2, s.badgeNumber("c"))
    }

    @Test
    fun bottomBarVisibleEnabledAtOne() {
        val s = MediaPickerSelectionState().toggle("x")
        assertTrue(s.count >= 1)
        assertTrue(s.canAdd)
    }

    @Test
    fun bottomBarHiddenDisabledAtZero() {
        val s = MediaPickerSelectionState()
        assertEquals(0, s.count)
        assertFalse(s.canAdd)
    }
}
