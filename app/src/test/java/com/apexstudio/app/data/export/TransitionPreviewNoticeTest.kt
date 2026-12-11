package com.apexstudio.app.data.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The preview banner must stay plain language: one short sentence a
 * non-technical user understands, honest that the exported video still
 * includes the transition, and silent for deliberate compare mode.
 */
class TransitionPreviewNoticeTest {

    private val jargon = listOf(
        "shader", "global", "whole-project", "main-track", "representable",
        "unavailable", "fallback", "render", "composition", "legacy",
    )

    @Test
    fun `every blocker message is plain and jargon free`() {
        for (blocker in TransitionPreviewBlocker.entries) {
            val message = transitionPreviewBlockerMessage(blocker)
            assertTrue(message.isNotBlank())
            assertTrue("too long: $message", message.length <= 140)
            for (word in jargon) {
                assertFalse("$blocker mentions '$word': $message", message.lowercase().contains(word))
            }
        }
    }

    @Test
    fun `real limitations promise the transition is still exported`() {
        for (blocker in TransitionPreviewBlocker.entries) {
            if (blocker == TransitionPreviewBlocker.BEFORE_AFTER_COMPARE) continue
            val message = transitionPreviewBlockerMessage(blocker)
            assertTrue(
                "$blocker must disclose preview vs export: $message",
                message.contains("won't play in preview") || message.contains("can't play in preview"),
            )
            assertTrue(
                "$blocker must promise export inclusion: $message",
                message.contains("still be in your exported video"),
            )
        }
    }

    @Test
    fun `compare mode and no blocker show no banner`() {
        assertNull(transitionPreviewNoticeText(null))
        assertNull(transitionPreviewNoticeText(TransitionPreviewBlocker.BEFORE_AFTER_COMPARE))
    }

    @Test
    fun `other blockers show their plain message`() {
        assertEquals(
            transitionPreviewBlockerMessage(TransitionPreviewBlocker.GLOBAL_OVERLAYS),
            transitionPreviewNoticeText(TransitionPreviewBlocker.GLOBAL_OVERLAYS),
        )
    }
}
