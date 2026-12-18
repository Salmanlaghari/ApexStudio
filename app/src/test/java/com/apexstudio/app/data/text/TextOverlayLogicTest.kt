package com.apexstudio.app.data.text

import com.apexstudio.app.domain.model.CaptionWord
import com.apexstudio.app.domain.model.OverlayKind
import com.apexstudio.app.domain.model.StickerOverlay
import com.apexstudio.app.domain.model.TextAnim21
import com.apexstudio.app.domain.model.TextOverlay
import com.apexstudio.app.presentation.state.OverlayCommand
import com.apexstudio.app.presentation.state.OverlayUndoStack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Text & Overlay Fix Pack v1.2 (adapted) — animations, karaoke, compositor, commands. */
class TextOverlayLogicTest {

    private fun text(
        id: String = "t1",
        text: String = "hello brave world",
        animationType: String = "NONE",
        startMs: Long = 1000L,
        endMs: Long = 5000L
    ) = TextOverlay(
        id = id, text = text, startMs = startMs, endMs = endMs,
        animationType = animationType, animationDurationMs = 800L
    )

    @Test
    fun `twenty two animations map to engine ids`() {
        assertEquals(22, TextAnim21.values().size)
        assertEquals(TextAnim21.SPIN_IN, TextAnim21.fromEngineId("SPIN_IN"))
        assertEquals(TextAnim21.FLIP_3D_X, TextAnim21.fromEngineId("3D_FLIP_X"))
    }

    @Test
    fun `smooth add fades plain text but not captions or intros`() {
        val plain = text()
        assertEquals(0f, TextAnimationEngine.smoothAddAlpha(plain, 1000L), 0.001f)
        assertTrue(TextAnimationEngine.smoothAddAlpha(plain, 1125L) in 0.5f..0.9f)
        assertEquals(1f, TextAnimationEngine.smoothAddAlpha(plain, 2000L), 0.001f)
        // Engine compute applies it (preview = export).
        assertTrue(TextAnimEngine.compute(plain, 1125L).alpha < 1f)
        assertEquals(1f, TextAnimEngine.compute(plain, 2000L).alpha, 0.001f)
        assertTrue(TextAnimEngine.isAnimated(plain))

        val caption = plain.copy(captionStyleId = "karaoke")
        assertEquals(1f, TextAnimationEngine.smoothAddAlpha(caption, 1000L), 0f)
        val intro = text(animationType = "FADE_IN")
        assertEquals(1f, TextAnimationEngine.smoothAddAlpha(intro, 1000L), 0f)
    }

    @Test
    fun `new animations produce real per-frame state`() {
        val spin = TextAnimationEngine.resolve(text(animationType = "SPIN_IN"), 1400L)
        assertTrue(spin.rotationDeg > 0f && spin.rotationDeg < 360f)
        val spinDone = TextAnimationEngine.resolve(text(animationType = "SPIN_IN"), 5000L)
        assertEquals(0f, spinDone.rotationDeg, 0.01f)

        val glitchA = TextAnimationEngine.resolve(text(animationType = "GLITCH_IN"), 1200L)
        val glitchB = TextAnimationEngine.resolve(text(animationType = "GLITCH_IN"), 1200L)
        assertEquals(glitchA.params(), glitchB.params()) // deterministic

        val wave = TextAnimationEngine.resolve(text(animationType = "WAVE_IN"), 1400L)
        assertEquals(wave.perCharDyFrac.size, "hello brave world".length)
        assertTrue(wave.perCharAlpha.any { it < 1f })
    }

    @Test
    fun `karaoke split wordAt and persisted words win`() {
        val words = TextAnimationEngine.splitIntoWords("hello brave world", 1000L, 3000L)
        assertEquals(3, words.size)
        assertEquals(1000L, words.first().startMs)
        assertEquals(4000L, words.last().endMs)
        assertEquals(-1, TextAnimationEngine.wordAt(words, 500L))
        assertEquals(0, TextAnimationEngine.wordAt(words, 1100L))
        assertEquals(2, TextAnimationEngine.wordAt(words, 3900L))

        val persisted = text().copy(
            captionWords = listOf(CaptionWord("hello", 1000L, 2000L), CaptionWord("world", 2000L, 3000L))
        )
        assertEquals(1, TextAnimationEngine.resolve(persisted, 2500L).activeWord)
    }

    @Test
    fun `readCaptionWords tolerates malformed rows`() {
        val parsed = TextAnimationEngine.readCaptionWords(
            listOf(
                mapOf("word" to "b", "startMs" to 2000, "endMs" to 3000),
                mapOf("word" to "a", "startMs" to 1000L, "endMs" to 2000L),
                mapOf("word" to "", "startMs" to 0, "endMs" to 1),
                mapOf("startMs" to 0)
            )
        )
        assertEquals(listOf("a", "b"), parsed.map { it.word })
        assertTrue(TextAnimationEngine.readCaptionWords(null).isEmpty())
    }

    @Test
    fun `resolve params carry style alpha visible chars active word`() {
        val state = TextAnimationEngine.resolve(text(animationType = "TYPEWRITER"), 1400L)
        val params = state.params()
        assertTrue(params.getValue("visibleChars") < "hello brave world".length)
        assertTrue(params.containsKey("activeWord"))
        assertEquals("sans", state.style.fontFamily)
    }

    @Test
    fun `compositor z-order alpha safe area gizmo duplicate`() {
        val texts = listOf(text(id = "a"), text(id = "b").copy(x = 0.99f, captionStyleId = "k"))
        val stickers = listOf(
            StickerOverlay(id = "s1", startMs = 0L, endMs = 9000L)
        )
        val resolved = OverlayCompositor.resolvedOverlays(texts, stickers, 3000L)
        assertEquals(listOf("a", "b", "s1"), resolved.map { it.id })
        assertEquals(listOf(0, 1, 2), resolved.map { it.zIndex })
        assertEquals(OverlayKind.CAPTION, resolved[1].kind)
        assertEquals(OverlayKind.STICKER, resolved[2].kind)
        assertTrue(resolved[1].anchorXFrac <= 0.95f) // safe-area clamp
        assertEquals(3, OverlayCompositor.nextZ(texts, stickers))

        val gizmo = OverlayCompositor.gizmoOf(texts[0], 3000L)
        assertEquals(listOf("close", "rotate", "edit", "expand"), gizmo.handles)

        val dup = OverlayCompositor.duplicateText(texts[0], "a2")
        assertEquals("a2", dup.id)
        assertTrue(dup.x > texts[0].x)
    }

    @Test
    fun `overlay commands and undo redo`() {
        val stack = OverlayUndoStack()
        var layers = emptyList<TextOverlay>()
        layers = stack.execute(OverlayCommand.Add(text(id = "a")), layers)
        layers = stack.execute(OverlayCommand.Add(text(id = "b")), layers)
        layers = stack.execute(OverlayCommand.Reorder("b", 0), layers)
        assertEquals(listOf("b", "a"), layers.map { it.id })
        layers = stack.execute(OverlayCommand.Duplicate("a", "a2"), layers)
        assertEquals(3, layers.size)
        layers = stack.execute(OverlayCommand.SetAnimation("a", "SPIN_IN", 600L), layers)
        assertEquals("SPIN_IN", layers.first { it.id == "a" }.animationType)
        layers = stack.execute(OverlayCommand.Remove("b"), layers)
        assertEquals(2, layers.size)

        layers = stack.undo(layers)
        assertEquals(3, layers.size)
        layers = stack.redo(layers)
        assertEquals(2, layers.size)
        assertTrue(stack.canUndo)
    }
}
