package com.apexstudio.app.domain.model

/**
 * 9:16 short-video platform safe zones (Shorts / TikTok / Reels UI).
 *
 * Coordinates are normalised 0..1 inside the video frame (x from the left,
 * y from the top). The regions mark where the platform's own UI covers the
 * video: the top bar, the right-side action buttons and the bottom
 * caption/description area. These are approximations of the public layouts,
 * not official pixel guarantees.
 */
enum class ReelsSafeZonePlatform(val label: String) {
    YOUTUBE_SHORTS("Shorts"),
    TIKTOK("TikTok"),
    REELS("Reels")
}

data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
}

enum class SafeZoneKind(val label: String) {
    TOP_BAR("Top bar"),
    RIGHT_ACTIONS("Right buttons"),
    BOTTOM_CAPTION("Bottom caption")
}

data class SafeZoneRegion(val kind: SafeZoneKind, val bounds: NormalizedRect)

data class SafeZoneViolation(
    val clipId: String,
    val overlayId: String,
    val overlayText: String,
    val kinds: Set<SafeZoneKind>
)

object ReelsSafeZone {
    private const val DEFAULT_ASPECT_HEIGHT_OVER_WIDTH = 16f / 9f

    fun regions(platform: ReelsSafeZonePlatform): List<SafeZoneRegion> = when (platform) {
        ReelsSafeZonePlatform.YOUTUBE_SHORTS -> listOf(
            SafeZoneRegion(SafeZoneKind.TOP_BAR, NormalizedRect(0f, 0f, 1f, 0.10f)),
            SafeZoneRegion(SafeZoneKind.RIGHT_ACTIONS, NormalizedRect(0.84f, 0.48f, 1f, 0.88f)),
            SafeZoneRegion(SafeZoneKind.BOTTOM_CAPTION, NormalizedRect(0f, 0.82f, 1f, 1f))
        )
        ReelsSafeZonePlatform.TIKTOK -> listOf(
            SafeZoneRegion(SafeZoneKind.TOP_BAR, NormalizedRect(0f, 0f, 1f, 0.11f)),
            SafeZoneRegion(SafeZoneKind.RIGHT_ACTIONS, NormalizedRect(0.82f, 0.44f, 1f, 0.86f)),
            SafeZoneRegion(SafeZoneKind.BOTTOM_CAPTION, NormalizedRect(0f, 0.78f, 1f, 1f))
        )
        ReelsSafeZonePlatform.REELS -> listOf(
            SafeZoneRegion(SafeZoneKind.TOP_BAR, NormalizedRect(0f, 0f, 1f, 0.12f)),
            SafeZoneRegion(SafeZoneKind.RIGHT_ACTIONS, NormalizedRect(0.82f, 0.42f, 1f, 0.88f)),
            SafeZoneRegion(SafeZoneKind.BOTTOM_CAPTION, NormalizedRect(0f, 0.80f, 1f, 1f))
        )
    }

    /** Estimated overlay box in normalised 9:16 frame coordinates (glyph-width estimate). */
    fun estimateTextOverlayBounds(overlay: TextOverlay): NormalizedRect {
        val text = overlay.text.ifBlank { " " }
        val scale = overlay.sizeScale.takeIf { it.isFinite() && it > 0f }?.coerceIn(0.2f, 6f) ?: 1f
        val lines = text.split('\n')
        val longest = (lines.maxOfOrNull { it.length } ?: 1).coerceAtLeast(1)
        // Frame-height units: ~0.085 glyph height per sizeScale, ~0.5 width ratio.
        val heightFraction = (lines.size * 0.085f * 1.2f * scale).coerceIn(0.03f, 0.9f)
        val widthFraction = (longest * 0.085f * 0.5f * scale * DEFAULT_ASPECT_HEIGHT_OVER_WIDTH)
            .coerceIn(0.06f, 0.95f)
        val x = overlay.x.coerceIn(0f, 1f)
        val y = overlay.y.coerceIn(0f, 1f)
        val left: Float
        val right: Float
        when (overlay.textAlign.uppercase()) {
            "LEFT" -> { left = x; right = x + widthFraction }
            "RIGHT" -> { right = x; left = x - widthFraction }
            else -> { left = x - widthFraction / 2f; right = x + widthFraction / 2f }
        }
        val top = y - heightFraction / 2f
        val bottom = y + heightFraction / 2f
        return NormalizedRect(
            left = left.coerceIn(0f, 1f),
            top = top.coerceIn(0f, 1f),
            right = right.coerceIn(0f, 1f),
            bottom = bottom.coerceIn(0f, 1f)
        )
    }

    fun overlaps(a: NormalizedRect, b: NormalizedRect): Boolean =
        a.left < b.right && a.right > b.left && a.top < b.bottom && a.bottom > b.top

    fun violatedKinds(bounds: NormalizedRect, platform: ReelsSafeZonePlatform): Set<SafeZoneKind> =
        regions(platform).filter { overlaps(bounds, it.bounds) }.mapTo(linkedSetOf()) { it.kind }

    fun violations(clips: List<MediaClip>, platform: ReelsSafeZonePlatform): List<SafeZoneViolation> =
        clips.flatMap { clip ->
            clip.textOverlays.mapNotNull { overlay ->
                if (overlay.text.isBlank() || overlay.id == APEX_WATERMARK_OVERLAY_ID) return@mapNotNull null
                val kinds = violatedKinds(estimateTextOverlayBounds(overlay), platform)
                if (kinds.isEmpty()) null
                else SafeZoneViolation(clip.id, overlay.id, overlay.text, kinds)
            }
        }

    /** Moves an overlay anchor out of every violated zone; returns null when no move can clear it. */
    fun clearOfZones(overlay: TextOverlay, platform: ReelsSafeZonePlatform): TextOverlay? {
        var x = overlay.x
        var y = overlay.y
        val gap = 0.015f
        repeat(3) {
            val candidate = overlay.copy(x = x, y = y)
            val bounds = estimateTextOverlayBounds(candidate)
            val kinds = violatedKinds(bounds, platform)
            if (kinds.isEmpty()) return candidate.takeIf { it.x != overlay.x || it.y != overlay.y }
            if (SafeZoneKind.TOP_BAR in kinds) {
                val zone = regions(platform).first { it.kind == SafeZoneKind.TOP_BAR }.bounds
                y = maxOf(y, zone.bottom + bounds.height / 2f + gap)
            }
            if (SafeZoneKind.BOTTOM_CAPTION in kinds) {
                val zone = regions(platform).first { it.kind == SafeZoneKind.BOTTOM_CAPTION }.bounds
                y = minOf(y, zone.top - bounds.height / 2f - gap)
            }
            if (SafeZoneKind.RIGHT_ACTIONS in kinds) {
                val zone = regions(platform).first { it.kind == SafeZoneKind.RIGHT_ACTIONS }.bounds
                x = when (overlay.textAlign.uppercase()) {
                    "LEFT" -> minOf(x, zone.left - bounds.width - gap)
                    "RIGHT" -> minOf(x, zone.left - gap)
                    else -> minOf(x, zone.left - bounds.width / 2f - gap)
                }
            }
            x = x.coerceIn(0.02f, 0.98f)
            y = y.coerceIn(0.02f, 0.98f)
        }
        val finalOverlay = overlay.copy(x = x, y = y)
        return finalOverlay.takeIf {
            violatedKinds(estimateTextOverlayBounds(it), platform).isEmpty() &&
                (it.x != overlay.x || it.y != overlay.y)
        }
    }
}
