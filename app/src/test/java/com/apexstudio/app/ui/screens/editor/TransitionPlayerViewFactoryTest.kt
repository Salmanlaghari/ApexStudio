package com.apexstudio.app.ui.screens.editor

import android.content.Context
import android.view.SurfaceView
import android.view.TextureView
import androidx.media3.common.Player
import androidx.media3.transformer.CompositionPlayer
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy

/**
 * Transition preview surface contract.
 *
 * 17 Dec 2026: a CompositionPlayer throws on a TextureView
 * (UnsupportedOperationException "class android.view.TextureView. Use
 * CompositionPlayer.setVideoSurface() for Surface output"), so THAT player
 * must keep the SurfaceView-backed layout.
 *
 * 2 Jan 2027 (Prince: "transition black screen par aa gaya hai"): the live
 * transition preview is now a plain ExoPlayer playing source heads + baked
 * bridge MP4s. A SurfaceView sits behind the app window and depends on a
 * punched hole in a Compose hierarchy that paints an opaque black background,
 * so the revealed transition surface rendered pure black. An ExoPlayer
 * renders into a TextureView (the main source preview already does, with
 * setVideoEffects) and a TextureView honours Compose alpha, so the transition
 * frame is composited in-window above the source.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TransitionPlayerViewFactoryTest {
    @Test
    fun plainExoPlayerTransitionPreviewUsesAnAlphaComposableTextureView() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val playerView = createTransitionPlayerView(context, null)
        assertTrue(
            "the ExoPlayer transition preview must render into a TextureView: a " +
                "SurfaceView behind a Compose-painted black window rendered black",
            playerView.videoSurfaceView is TextureView,
        )
        assertFalse(playerView.videoSurfaceView is SurfaceView)
    }

    @Test
    fun compositionPlayerKeepsItsSurfaceViewLayout() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val compositionPlayer = fakeCompositionPlayer()
        val playerView = createTransitionPlayerView(context, compositionPlayer, bindPlayer = false)
        assertNotNull(playerView.videoSurfaceView)
        assertTrue(
            "CompositionPlayer throws on TextureView — its surface must stay a SurfaceView",
            playerView.videoSurfaceView is SurfaceView,
        )
    }

    @Test
    fun textureViewGuardKeepsSourcePlayerAndFallsBackWhenMissing() {
        // A non-CompositionPlayer preview player binds as-is; a missing
        // one falls back to the source ExoPlayer; neither stays null
        // (no crash, "No preview yet").
        val preview = fakePlayer()
        val source = fakePlayer()
        assertSame(preview, sourcePreviewPlayerForTextureView(preview, source))
        assertSame(source, sourcePreviewPlayerForTextureView(null, source))
        assertTrue(sourcePreviewPlayerForTextureView(null, null) == null)
    }

    private fun fakePlayer(): Player = Proxy.newProxyInstance(
        Player::class.java.classLoader,
        arrayOf(Player::class.java),
    ) { _, _, _ -> null } as Player

    /**
     * A CompositionPlayer instance is needed only for the `is` check inside
     * [createTransitionPlayerView]; the native GL graph cannot be built on the
     * JVM host, so this is an uninitialized-instance stand-in.
     */
    private fun fakeCompositionPlayer(): CompositionPlayer {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val field = unsafeClass.getDeclaredField("theUnsafe")
        field.isAccessible = true
        val unsafe = field.get(null)
        val allocateInstance = unsafeClass.getMethod("allocateInstance", Class::class.java)
        return allocateInstance.invoke(unsafe, CompositionPlayer::class.java) as CompositionPlayer
    }
}
