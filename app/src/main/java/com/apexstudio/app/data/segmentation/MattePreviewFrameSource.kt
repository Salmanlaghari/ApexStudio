package com.apexstudio.app.data.segmentation

import android.graphics.Bitmap
import android.view.TextureView
import java.lang.ref.WeakReference

/**
 * Holds the preview player's [TextureView] so the background-removal
 * preview can capture the frame the player is ALREADY displaying
 * while playing, instead of opening a second decoder
 * (MediaMetadataRetriever) that competes with playback for CPU and
 * hardware codec instances — the root cause of the frozen-picture /
 * audio-keeps-playing bug.
 *
 * The preview surface is a TextureView (see view_player.xml,
 * surface_type="texture_view"), so [TextureView.getBitmap] returns
 * the displayed frame — including any GL grade/crop the preview
 * installed, letterbox bars and all — scaled to the requested size.
 * The matte overlay stretches its cutout over the same stage box, so
 * capture geometry and display geometry match by construction.
 *
 * Capture is best-effort: any failure (surface not ready, detached,
 * device quirk) returns null and the caller falls back to a paced
 * retriever grab. The view is held weakly; the editor owns it.
 */
class MattePreviewFrameSource {

    @Volatile
    private var textureViewRef: WeakReference<TextureView>? = null

    /** Called from the preview's AndroidView factory/update. */
    fun register(textureView: TextureView?) {
        textureViewRef = textureView?.let { WeakReference(it) }
    }

    /**
     * Captures the currently displayed frame, longest side capped at
     * [maxSidePx]. Safe to call from a background thread; returns
     * null when no frame can be captured right now. The caller owns
     * (and must recycle) a non-null bitmap.
     */
    fun capture(maxSidePx: Int): Bitmap? {
        val view = textureViewRef?.get() ?: return null
        return try {
            if (!view.isAvailable) return null
            val (w, h) = MattePreviewPacer.captureSize(view.width, view.height, maxSidePx)
                ?: return null
            view.getBitmap(w, h)
        } catch (_: Exception) {
            null
        }
    }
}
