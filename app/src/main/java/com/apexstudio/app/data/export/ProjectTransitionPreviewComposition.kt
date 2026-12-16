package com.apexstudio.app.data.export

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.effect.MultipleInputVideoGraph
import androidx.media3.transformer.Composition
import androidx.media3.transformer.CompositionPlayer
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import com.apexstudio.app.data.gl.PackedTransitionGlEffect
import com.apexstudio.app.data.media.MediaUriResolver
import com.apexstudio.app.domain.model.ClipType
import androidx.media3.common.util.UnstableApi

/**
 * Gap length in microseconds for a transition sequence, or null when no gap
 * item may be added. Media3 rejects zero-length gaps (`addGap` builds an item
 * whose `setDurationUs` requires a positive duration), so the first entry —
 * which starts at timeline zero — must not get a leading gap at all.
 */
internal fun transitionGapUs(durationMs: Long): Long? = when {
    durationMs <= 0L -> null
    durationMs > Long.MAX_VALUE / 1_000L -> Long.MAX_VALUE
    else -> durationMs * 1_000L
}

/**
 * `EditedMediaItem.durationUs` for a transition item: the ORIGINAL media
 * duration, never the clipped presentation duration. CompositionPlayer
 * refuses items whose duration is unset and derives the presentation
 * duration by applying the clipping configuration to this value, which also
 * requires it to cover the clipping end. Saved clip durations can lag a
 * later trim extension, so the source end floors the value.
 */
internal fun transitionItemDurationUs(originalDurationMs: Long, sourceEndMs: Long): Long {
    val durationMs = maxOf(originalDurationMs, sourceEndMs).coerceAtLeast(1L)
    return if (durationMs > Long.MAX_VALUE / 1_000L) Long.MAX_VALUE else durationMs * 1_000L
}

/**
 * One padded video sequence per plan entry, shared by preview and export.
 * [itemsByEntry] holds each entry's items in timeline order — normally one,
 * but export adjustment-layer splitting can fragment an entry into several
 * consecutive items, and every fragment must land in its entry's sequence or
 * the composite loses it. Each sequence spans the full plan duration
 * (leading gap, items, trailing gap): the compositor only composites while
 * EVERY registered input has a queued frame, and output timestamps are
 * driven by the first sequence, so a sequence that simply ends at its
 * clip's timeline end would starve the composite for the rest of the
 * project. The compositor settings hide each input outside its own window,
 * so the padding frames never show.
 */
@UnstableApi
internal fun transitionVideoSequences(
    plan: ProjectTransitionTimeline.Plan,
    itemsByEntry: List<List<EditedMediaItem>>
): List<EditedMediaItemSequence> {
    require(itemsByEntry.size == plan.entries.size) {
        "Transition sequences need one item list per plan entry"
    }
    return plan.entries.mapIndexed { index, entry ->
        val builder = EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_VIDEO))
        transitionGapUs(entry.timelineStartMs)?.let { builder.addGap(it) }
        itemsByEntry[index].forEach { builder.addItem(it) }
        transitionGapUs(plan.durationMs - entry.timelineEndMs)?.let { builder.addGap(it) }
        builder.build()
    }
}

/**
 * Builds the real multi-sequence player preview for a transition-bearing V1 timeline.
 * Each visual input keeps its own effect graph; main-clip audio is rebuilt as one
 * non-overlapping sequence with a hard cut at each transition midpoint.
 */
@UnstableApi
internal fun buildProjectTransitionPreviewComposition(
    context: Context,
    plan: ProjectTransitionTimeline.Plan,
    outputWidth: Int,
    outputHeight: Int,
    previewEffectsByClipId: Map<String, List<Effect>>
): Composition {
    require(plan.transitions.isNotEmpty()) { "A transition preview needs at least one transition" }
    require(plan.entries.all { it.clip.type == ClipType.VIDEO }) {
        "Multi-input transition preview currently requires video-only main-track clips"
    }

    val itemsByEntry = plan.entries.map { entry ->
        val clip = entry.clip
        val mediaItem = MediaItem.Builder()
            .setUri(MediaUriResolver.resolvePlayableUri(context, clip.uri))
            .setMediaId("${clip.id}_transition_video")
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(entry.sourceStartMs)
                    .setEndPositionMs(entry.sourceEndMs)
                    .build()
            )
            .build()
        listOf(
            EditedMediaItem.Builder(mediaItem)
                .setDurationUs(transitionItemDurationUs(clip.durationMs, entry.sourceEndMs))
                .setEffects(
                    Effects(
                        emptyList(),
                        // Pin every input to the packed half size, exactly
                        // like export's projectItemOutputSizeTransformation.
                        // Without this the compositor received source-size
                        // frames (e.g. 1080x1920 into a 1280-wide packed
                        // texture) and the overlay quad geometry depended
                        // on the source resolution — halves overlapped or
                        // left clear-black gaps the transition shader then
                        // sampled as black (Prince, 16 Dec 2026).
                        previewEffectsByClipId[clip.id].orEmpty() +
                            projectItemOutputSizeTransformation(clip, outputWidth, outputHeight)
                    )
                )
                .build()
        )
    }
    val videoSequences = transitionVideoSequences(plan, itemsByEntry)

    val audioSequence = plan.audioSegments.takeIf { it.isNotEmpty() }?.let { segments ->
        val builder = EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_AUDIO))
        var cursorMs = 0L
        segments.forEach { segment ->
            transitionGapUs(segment.timelineStartMs - cursorMs)?.let { builder.addGap(it) }
            val clip = segment.clip
            val mediaItem = MediaItem.Builder()
                .setUri(MediaUriResolver.resolvePlayableUri(context, clip.uri))
                .setMediaId("${clip.id}_transition_audio")
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(segment.sourceStartMs)
                        .setEndPositionMs(segment.sourceEndMs)
                        .build()
                )
                .build()
            val audioProcessors = listOfNotNull(ExportEngine.volumeProcessorFor(clip.volume))
            builder.addItem(
                EditedMediaItem.Builder(mediaItem)
                    .setDurationUs(transitionItemDurationUs(clip.durationMs, segment.sourceEndMs))
                    .setEffects(Effects(audioProcessors, emptyList()))
                    .build()
            )
            cursorMs = segment.timelineEndMs
        }
        transitionGapUs(plan.durationMs - cursorMs)?.let { builder.addGap(it) }
        builder.build()
    }

    val sequences = videoSequences + listOfNotNull(audioSequence)
    return Composition.Builder(sequences)
        .setVideoCompositorSettings(ProjectTransitionCompositorSettings(plan, outputWidth, outputHeight))
        .setEffects(Effects(emptyList(), listOf(PackedTransitionGlEffect(plan))))
        .build()
}

@UnstableApi
internal fun createProjectTransitionPreviewPlayer(context: Context): CompositionPlayer =
    CompositionPlayer.Builder(context)
        .setVideoGraphFactory(MultipleInputVideoGraph.Factory())
        .build()
