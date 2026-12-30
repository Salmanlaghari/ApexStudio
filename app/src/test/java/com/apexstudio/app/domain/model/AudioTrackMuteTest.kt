package com.apexstudio.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure mute logic for audio tracks:
 *  - [AudioTrack.effectiveVolume] / [effectiveVolumeAt] return 0 when muted.
 *  - Unmuted returns the configured volume (falling back to scalar [volume]
 *    when no volume keyframes exist).
 *  - Muting is a project-state write ([EditorViewModel.toggleAudioTrackMute]
 *    dual-writes to the preview engine and persists), so it silences both
 *    preview and export and survives reopen.
 */
class AudioTrackMuteTest {

    @Test
    fun effectiveVolumeIsZeroWhenMuted() {
        val track = AudioTrack(
            id = "a1", name = "Music", uri = "file:///music.mp3",
            volume = 0.8f, isMuted = true
        )
        assertEquals(0f, track.effectiveVolume(), 0.0001f)
    }

    @Test
    fun effectiveVolumeReturnsVolumeWhenUnmuted() {
        val track = AudioTrack(
            id = "a1", name = "Music", uri = "file:///music.mp3",
            volume = 0.6f, isMuted = false
        )
        assertEquals(0.6f, track.effectiveVolume(), 0.0001f)
    }

    @Test
    fun effectiveVolumeCoercesVolumeToZeroOne() {
        val over = AudioTrack(id = "a1", name = "M", uri = "u", volume = 1.5f, isMuted = false)
        assertEquals(1f, over.effectiveVolume(), 0.0001f)
        val under = AudioTrack(id = "a1", name = "M", uri = "u", volume = -0.3f, isMuted = false)
        assertEquals(0f, under.effectiveVolume(), 0.0001f)
    }

    @Test
    fun effectiveVolumeAtIsZeroWhenMuted() {
        val track = AudioTrack(
            id = "a1", name = "Music", uri = "file:///music.mp3",
            volume = 0.7f, isMuted = true
        )
        assertEquals(0f, track.effectiveVolumeAt(10_000L), 0.0001f)
    }

    @Test
    fun effectiveVolumeAtReturnsVolumeWhenUnmutedNoKeyframes() {
        val track = AudioTrack(
            id = "a1", name = "Music", uri = "file:///music.mp3",
            volume = 0.5f, isMuted = false
        )
        // No volume keyframes -> volumeAt() falls back to scalar [volume].
        assertEquals(0.5f, track.effectiveVolumeAt(0L), 0.0001f)
        assertEquals(0.5f, track.effectiveVolumeAt(999_999_999L), 0.0001f)
    }

    @Test
    fun toggleFlipsMutedState() {
        var track = AudioTrack(id = "a1", name = "M", uri = "u", volume = 0.5f, isMuted = false)
        assertFalse(track.isMuted)
        val muted = track.copy(isMuted = true)
        assertTrue(muted.isMuted)
        assertEquals(0f, muted.effectiveVolume(), 0.0001f)
        val unMuted = muted.copy(isMuted = false)
        assertFalse(unMuted.isMuted)
        assertEquals(0.5f, unMuted.effectiveVolume(), 0.0001f)
    }
}
