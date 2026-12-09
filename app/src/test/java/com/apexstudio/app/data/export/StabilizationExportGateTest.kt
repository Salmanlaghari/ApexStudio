package com.apexstudio.app.data.export

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.StabilizationSettings
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class StabilizationExportGateTest {

    private fun clip(stabilization: StabilizationSettings) = MediaClip(
        id = "c1", name = "clip.mp4", uri = "file:///clip.mp4",
        durationMs = 10_000L, trimEndMs = 10_000L, type = ClipType.VIDEO,
        stabilization = stabilization
    )

    private fun gate(clip: MediaClip) = projectStabilizationUnsupportedReason(clip.stabilization)

    @Test
    fun validStabilizationSettingsPassGate() {
        val clips = listOf(clip(StabilizationSettings(enabled = true, smoothness = 0.7f)))
        assertNull(gate(clips[0]))
    }

    @Test
    fun disabledStabilizationPassesGate() {
        val clips = listOf(clip(StabilizationSettings()))
        assertNull(gate(clips[0]))
    }

    @Test
    fun outOfRangeSmoothnessFailsClosed() {
        val clips = listOf(clip(StabilizationSettings(enabled = true, smoothness = 1.5f)))
        assertNotNull(gate(clips[0]))
    }

    @Test
    fun nanSmoothnessFailsClosed() {
        val clips = listOf(clip(StabilizationSettings(enabled = true, smoothness = Float.NaN)))
        assertNotNull(gate(clips[0]))
    }
}
