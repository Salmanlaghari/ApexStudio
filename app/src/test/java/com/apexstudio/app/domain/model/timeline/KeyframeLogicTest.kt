package com.apexstudio.app.domain.model.timeline

import com.apexstudio.app.domain.model.Keyframe as LegacyKeyframe
import com.apexstudio.app.domain.model.KeyframeCurve
import com.apexstudio.app.domain.model.KeyframeParam
import com.apexstudio.app.domain.model.KeyframeTrack
import com.apexstudio.app.presentation.state.KeyframeCommand
import com.apexstudio.app.presentation.state.KeyframeUndoStack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Keyframe Fix Pack v1.1 (adapted) — runtime, commands, curve parity. */
class KeyframeLogicTest {

    private fun track(vararg keys: LegacyKeyframe) = KeyframeTrack(keys.toList())

    @Test
    fun `eight curve presets map onto real curves including bounce`() {
        assertEquals(8, KeyframeCurvePreset.values().size)
        assertEquals(KeyframeCurve.BEZIER, KeyframeCurvePreset.SMOOTH_BEZIER.curve)
        assertEquals(KeyframeCurve.BOUNCE, KeyframeCurvePreset.BOUNCE.curve)
        assertEquals(KeyframeCurve.HOLD, KeyframeCurvePreset.HOLD.curve)
    }

    @Test
    fun `speed presets map Slow Normal Fast Smooth Bounce onto real evaluated curves`() {
        val base = LegacyKeyframe(id = "k1", timeMs = 0L, scale = 1f)
        assertEquals(
            listOf("Slow", "Normal", "Fast", "Smooth", "Bounce"),
            KeyframeSpeedPreset.entries.map { it.label }
        )
        KeyframeSpeedPreset.entries.forEach { preset ->
            val applied = preset.applyTo(base)
            assertTrue("${preset.label} must match after apply", preset.matches(applied))
            val mid = com.apexstudio.app.domain.model.KeyframeCurveMath.evaluate(
                0.5f, applied.curve,
                applied.bezierCp1X, applied.bezierCp1Y,
                applied.bezierCp2X, applied.bezierCp2Y
            )
            assertTrue("${preset.label} mid progress must be finite", mid.isFinite())
        }
        val slow = KeyframeSpeedPreset.SLOW.applyTo(base)
        val fast = KeyframeSpeedPreset.FAST.applyTo(base)
        val slowMid = com.apexstudio.app.domain.model.KeyframeCurveMath.evaluate(
            0.5f, slow.curve, slow.bezierCp1X, slow.bezierCp1Y, slow.bezierCp2X, slow.bezierCp2Y
        )
        val fastMid = com.apexstudio.app.domain.model.KeyframeCurveMath.evaluate(
            0.5f, fast.curve, fast.bezierCp1X, fast.bezierCp1Y, fast.bezierCp2X, fast.bezierCp2Y
        )
        assertTrue("Fast must progress further than Slow at t=0.5 (fast=$fastMid, slow=$slowMid)", fastMid > slowMid)
    }

    @Test
    fun `bounce and elastic require the legacy curve path`() {
        // Regression: these two were missing, so the typed-timeline branch
        // rendered them as SMOOTH in preview and export.
        assertTrue(KeyframeRuntime.requiresLegacyCurvePath(KeyframeCurve.BOUNCE))
        assertTrue(KeyframeRuntime.requiresLegacyCurvePath(KeyframeCurve.ELASTIC))
        assertTrue(KeyframeRuntime.requiresLegacyCurvePath(KeyframeCurve.SPRING))
        assertTrue(KeyframeRuntime.requiresLegacyCurvePath(KeyframeCurve.HOLD))
        assertFalse(KeyframeRuntime.requiresLegacyCurvePath(KeyframeCurve.LINEAR))
        assertFalse(KeyframeRuntime.requiresLegacyCurvePath(KeyframeCurve.EASE_IN))
        assertFalse(KeyframeRuntime.requiresLegacyCurvePath(KeyframeCurve.EASE_OUT))
        val bounce = track(
            LegacyKeyframe("a", 0L),
            LegacyKeyframe("b", 1000L, scale = 2f, curve = KeyframeCurve.BOUNCE)
        )
        assertTrue(KeyframeRuntime.trackRequiresLegacyCurvePath(bounce))
    }

    @Test
    fun `clip-local conversion round-trips and migration is idempotent`() {
        assertEquals(500L, KeyframeRuntime.toClipLocalMs(2500L, 2000L))
        assertEquals(2500L, KeyframeRuntime.toAbsoluteMs(500L, 2000L))
        assertEquals(0L, KeyframeRuntime.toClipLocalMs(1000L, 2000L))

        val absolute = track(LegacyKeyframe("a", 2000L), LegacyKeyframe("b", 3000L))
        val local = KeyframeRuntime.migrateAbsoluteToClipLocal(absolute, 2000L, false)
        assertEquals(listOf(0L, 1000L), local.keyframes.map { it.timeMs })
        // Second call with the marker set must not shift again.
        val again = KeyframeRuntime.migrateAbsoluteToClipLocal(local, 2000L, true)
        assertEquals(local, again)
        val back = KeyframeRuntime.migrateClipLocalToAbsolute(local, 2000L)
        assertEquals(listOf(2000L, 3000L), back.keyframes.map { it.timeMs })
    }

    @Test
    fun `clip move shifts keys keeping clip-local offset`() {
        val t = track(LegacyKeyframe("a", 2000L), LegacyKeyframe("b", 3000L))
        val moved = KeyframeRuntime.shiftTrack(t, 1500L)
        assertEquals(listOf(3500L, 4500L), moved.keyframes.map { it.timeMs })
        assertEquals(
            listOf(500L, 1500L),
            moved.keyframes.map { KeyframeRuntime.toClipLocalMs(it.timeMs, 3000L) }
        )
        val clamped = KeyframeRuntime.shiftTrack(t, -5000L)
        assertEquals(listOf(0L, 0L), clamped.keyframes.map { it.timeMs })
    }

    @Test
    fun `snap candidates are playhead and bounds never other diamonds`() {
        val t = track(LegacyKeyframe("a", 1000L), LegacyKeyframe("b", 2000L))
        val candidates = KeyframeRuntime.snapCandidates(t, 1500L, 0L, 4000L, "a")
        assertEquals(listOf(0L, 1500L, 4000L), candidates)
        assertEquals(1500L, KeyframeRuntime.snapMs(1450L, candidates, 120L))
        assertEquals(1800L, KeyframeRuntime.snapMs(1800L, candidates, 120L))
    }

    @Test
    fun `auto-key first manual then update near else insert`() {
        assertEquals(
            KeyframeRuntime.AutoKeyDecision.MANUAL_FIRST,
            KeyframeRuntime.autoKeyDecision(KeyframeTrack(), 500L)
        )
        assertNull(KeyframeRuntime.autoKeyTargetMs(KeyframeTrack(), 500L))
        val t = track(LegacyKeyframe("a", 1000L))
        assertEquals(
            KeyframeRuntime.AutoKeyDecision.UPDATE_NEAR,
            KeyframeRuntime.autoKeyDecision(t, 1100L)
        )
        assertEquals(1000L, KeyframeRuntime.autoKeyTargetMs(t, 1100L))
        assertEquals(
            KeyframeRuntime.AutoKeyDecision.INSERT_NEW,
            KeyframeRuntime.autoKeyDecision(t, 3000L)
        )
        assertEquals(3000L, KeyframeRuntime.autoKeyTargetMs(t, 3000L))
    }

    @Test
    fun `drag accumulates from gesture start and clamps`() {
        // 100px of a 1000px ruler over 10s = +1000ms from the start time.
        assertEquals(2000L, KeyframeRuntime.dragTargetMs(1000L, 100f, 1000f, 10_000L))
        assertEquals(0L, KeyframeRuntime.dragTargetMs(1000L, -500f, 1000f, 10_000L))
        assertEquals(10_000L, KeyframeRuntime.dragTargetMs(9000L, 500f, 1000f, 10_000L))
        assertEquals(1000L, KeyframeRuntime.dragTargetMs(1000L, 100f, 0f, 10_000L))
    }

    @Test
    fun `frame stepping and frame snap`() {
        assertEquals(33L, KeyframeRuntime.frameDurationMs(30))
        assertEquals(1033L, KeyframeRuntime.stepFrames(1000L, 30, 1))
        assertEquals(0L, KeyframeRuntime.stepFrames(10L, 30, -1))
        assertEquals(990L, KeyframeRuntime.snapToFrame(1000L, 30))
    }

    @Test
    fun `commands add move with snap delete curve and param`() {
        var t = KeyframeTrack()
        t = KeyframeCommand.Add(LegacyKeyframe("a", 1000L)).apply(t)
        t = KeyframeCommand.Add(LegacyKeyframe("b", 2000L)).apply(t)
        assertEquals(2, t.keyframes.size)
        // Same-time add with a different id is rejected (no duplicates).
        t = KeyframeCommand.Add(LegacyKeyframe("c", 2000L, scale = 2f)).apply(t)
        assertEquals(2, t.keyframes.size)
        assertEquals(1f, t.keyframes.first { it.timeMs == 2000L }.scale, 0f)

        // Move onto an occupied time is rejected; snap to playhead works.
        t = KeyframeCommand.Move("a", 2000L).apply(t)
        assertEquals(1000L, t.keyframes.first { it.id == "a" }.timeMs)
        t = KeyframeCommand.Move("a", 1450L, listOf(1500L), 120L).apply(t)
        assertEquals(1500L, t.keyframes.first { it.id == "a" }.timeMs)

        t = KeyframeCommand.SetCurve("a", KeyframeCurve.SPRING).apply(t)
        assertEquals(KeyframeCurve.SPRING, t.keyframes.first { it.id == "a" }.curve)

        t = KeyframeCommand.UpsertParam("a", KeyframeParam.SCALE, 1.5f).apply(t)
        assertEquals(1.5f, t.keyframes.first { it.id == "a" }.scale, 0f)

        t = KeyframeCommand.Remove("a").apply(t)
        assertEquals(1, t.keyframes.size)
        t = KeyframeCommand.Clear.apply(t)
        assertTrue(t.keyframes.isEmpty())
    }

    @Test
    fun `undo redo stack and no-op does not burn history`() {
        val stack = KeyframeUndoStack()
        var t = KeyframeTrack()
        t = stack.execute(KeyframeCommand.Add(LegacyKeyframe("a", 1000L)), t)
        assertTrue(stack.canUndo)
        assertFalse(stack.canRedo)
        // No-op remove: same track, no new history entry.
        val same = stack.execute(KeyframeCommand.Remove("missing"), t)
        assertEquals(t, same)

        t = stack.undo(t)
        assertTrue(t.keyframes.isEmpty())
        assertTrue(stack.canRedo)
        t = stack.redo(t)
        assertEquals(1, t.keyframes.size)
        // Undo past the bottom is a no-op.
        t = stack.undo(t)
        t = stack.undo(t)
        assertTrue(t.keyframes.isEmpty())
    }

    @Test
    fun `transform params carry every keyframed value`() {
        val t = track(
            LegacyKeyframe("a", 0L, scale = 1f),
            LegacyKeyframe("b", 1000L, scale = 2f, opacity = 0.5f, curve = KeyframeCurve.LINEAR)
        )
        val params = KeyframeRuntime.transformParams(t.interpolateAt(500L))
        assertEquals(1.5f, params.getValue("scale"), 0.001f)
        assertEquals(0.75f, params.getValue("opacity"), 0.001f)
        assertEquals(1f, params.getValue("saturation"), 0f)
    }
}
