package com.apexstudio.app.ui.screens.editor

import android.content.Context
import android.view.SurfaceView
import android.view.TextureView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Regression for the 17 Dec 2026 editor-open crash:
 * UnsupportedOperationException "class android.view.TextureView.
 * Use CompositionPlayer.setVideoSurface() for Surface output" —
 * the transition CompositionPlayer was bound to the TextureView
 * PlayerView (view_player.xml). Its surface must stay a SurfaceView.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TransitionPlayerViewFactoryTest {
    @Test
    fun transitionFactoryInflatesSurfaceViewNotTextureView() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val playerView = createTransitionPlayerView(context, null)
        assertTrue(
            "view_player_surface.xml must provide a SurfaceView surface; " +
                "CompositionPlayer throws on TextureView",
            playerView.videoSurfaceView is SurfaceView,
        )
        assertFalse(
            "transition surface must never be a TextureView",
            playerView.videoSurfaceView is TextureView,
        )
    }

    @Test
    fun textureViewGuardFallsBackToSourcePlayer() {
        // No player at all stays null (no crash, "No preview yet").
        assertTrue(sourcePreviewPlayerForTextureView(null, null) == null)
    }
}
