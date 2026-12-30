package com.apexstudio.app.data.export

import android.content.Context
import android.util.Log
import androidx.media3.common.Effect
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A segment of the project timeline as the preview player will see it.
 *
 * The preview is played back as a single ExoPlayer playlist: `Source` segments come straight
 * from the media timeline and `Bridge` segments are rendered once (baked) into a transitional
 * clip. Splitting the project into those two kinds of segment lets us avoid the old approach,
 * which built one padded sequence per clip covering the whole timeline and handed them to a
 * `MultipleInputVideoGraph`. On long timelines that graph starves: inputs do not get processed
 * in time, junctions show up black, and the preview can hang. Rendering only the overlap window
 * of each junction offline and putting the result into a playlist removes that starvation.
 */
internal sealed interface TransitionPreviewSegment {
    val projectStartMs: Long
    val projectEndMs: Long
    val durationMs: Long get() = projectEndMs - projectStartMs

    /** A non-overlap part of a single entry, i.e. plain source material in the project timeline. */
    data class Source(
        val entry: ProjectTransitionTimeline.Entry,
        override val projectStartMs: Long,
        override val projectEndMs: Long,
        val sourceStartMs: Long,
        val sourceEndMs: Long
    ) : TransitionPreviewSegment

    /**
     * A rendered bridge for one transition. The bridge output replaces the transition window
     * [projectStartMs, projectEndMs) in the project timeline.
     */
    data class Bridge(
        val transition: ProjectTransitionTimeline.Transition,
        override val projectStartMs: Long,
        override val projectEndMs: Long
    ) : TransitionPreviewSegment
}

internal data class TransitionPlaylistPosition(val index: Int, val offsetMs: Long)

internal data class TransitionBridgeWindows(
    val fromSourceStartMs: Long,
    val fromSourceEndMs: Long,
    val toSourceStartMs: Long,
    val toSourceEndMs: Long
)

/**
 * Pure geometry/pure helpers for turning a [ProjectTransitionTimeline.Plan] into preview
 * segments and mapping between project time and playlist time.
 */
internal object TransitionSegmentPlanner {
    private const val VERSION = 1

    /**
     * Partition [0, plan.durationMs) into alternating Source/Bridge segments.
     *
     * For each entry the part that overlaps a transition belongs to that transition's bridge;
     * everything else belongs to the entry as plain source. When a clip is between two
     * transitions, only the middle (non-overlap) part contributes a Source segment.
     *
     * Source source offsets are derived from [ProjectTransitionTimeline.Entry.sourceTimeAtOutputOffset]
     * so trimming/speed is respected. Zero-length segments are omitted and the result is
     * contiguous over exactly [0, plan.durationMs).
     */
    fun partition(plan: ProjectTransitionTimeline.Plan): List<TransitionPreviewSegment> {
        if (plan.durationMs <= 0L) return emptyList()
        if (plan.entries.isEmpty()) return emptyList()

        val sortedEntries = plan.entries.sortedBy { it.timelineStartMs }
        val sortedTransitions = plan.transitions.sortedBy { it.startMs }

        val segments = ArrayList<TransitionPreviewSegment>(sortedEntries.size + sortedTransitions.size)

        // Map each entry to the transitions whose windows touch it, so we can compute the
        // entry's non-overlap regions.
        for (entry in sortedEntries) {
            val entryStart = entry.timelineStartMs
            val entryEnd = entry.timelineEndMs
            if (entryEnd <= entryStart) continue

            val touching = sortedTransitions.filter { t ->
                t.endMs > entryStart && t.startMs < entryEnd
            }.sortedBy { it.startMs }

            var cursor = entryStart
            for (t in touching) {
                val overlapStart = maxOf(cursor, t.startMs)
                val overlapEnd = minOf(entryEnd, t.endMs)
                if (overlapStart < overlapEnd) {
                    if (overlapStart > cursor) {
                        segments.add(
                            sourceSegment(entry, cursor, overlapStart)
                        )
                    }
                    cursor = maxOf(cursor, overlapEnd)
                }
            }
            if (cursor < entryEnd) {
                segments.add(sourceSegment(entry, cursor, entryEnd))
            }
        }

        // Bridges.
        for (t in sortedTransitions) {
            if (t.endMs > t.startMs) {
                segments.add(TransitionPreviewSegment.Bridge(t, t.startMs, t.endMs))
            }
        }

        // Contiguity: entries and bridges should exactly tile [0, duration). Sort and drop
        // any degenerate pieces defensively.
        // Entries' non-overlap parts plus bridge windows tile
        // [0, plan.durationMs) exactly for a well-formed plan.
        return segments
            .filter { it.projectEndMs > it.projectStartMs }
            .sortedBy { it.projectStartMs }
    }

    private fun sourceSegment(
        entry: ProjectTransitionTimeline.Entry,
        projectStartMs: Long,
        projectEndMs: Long
    ): TransitionPreviewSegment.Source {
        val relStart = projectStartMs - entry.timelineStartMs
        val relEnd = projectEndMs - entry.timelineStartMs
        return TransitionPreviewSegment.Source(
            entry = entry,
            projectStartMs = projectStartMs,
            projectEndMs = projectEndMs,
            sourceStartMs = entry.sourceTimeAtOutputOffset(relStart),
            sourceEndMs = entry.sourceTimeAtOutputOffset(relEnd)
        )
    }

    /**
     * Map [projectMs] to a position in the rendered playlist. Half-open lookup: a project
     * position inside [segment.projectStartMs, segment.projectEndMs) maps to that segment with
     * the offset. A position equal to the total duration maps to the last segment at its end.
     */
    fun projectToPlaylist(
        segments: List<TransitionPreviewSegment>,
        projectMs: Long
    ): TransitionPlaylistPosition? {
        if (segments.isEmpty()) return null
        val total = segments.last().projectEndMs
        if (total <= 0L) return null

        val clamped = projectMs.coerceIn(0L, total)
        if (clamped == total) {
            val last = segments.last()
            return TransitionPlaylistPosition(
                index = segments.lastIndex,
                offsetMs = last.durationMs
            )
        }

        var lo = 0
        var hi = segments.lastIndex
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val s = segments[mid]
            when {
                clamped < s.projectStartMs -> hi = mid - 1
                clamped >= s.projectEndMs -> lo = mid + 1
                else -> {
                    val offset = (clamped - s.projectStartMs).coerceIn(0L, s.durationMs)
                    return TransitionPlaylistPosition(index = mid, offsetMs = offset)
                }
            }
        }

        // Numerical safety: snap to the segment containing the clamped point.
        for (s in segments) {
            if (clamped >= s.projectStartMs && clamped < s.projectEndMs) {
                val offset = (clamped - s.projectStartMs).coerceIn(0L, s.durationMs)
                return TransitionPlaylistPosition(
                    index = segments.indexOf(s),
                    offsetMs = offset
                )
            }
        }
        val last = segments.last()
        return TransitionPlaylistPosition(
            index = segments.lastIndex,
            offsetMs = last.durationMs
        )
    }

    /**
     * Inverse of [projectToPlaylist]. [index] is clamped into range and [offsetMs] into the
     * segment's duration. Returns 0 for an empty segment list.
     */
    fun playlistToProjectMs(
        segments: List<TransitionPreviewSegment>,
        index: Int,
        offsetMs: Long
    ): Long {
        if (segments.isEmpty()) return 0L
        val safeIndex = index.coerceIn(0, segments.lastIndex)
        val s = segments[safeIndex]
        val offset = offsetMs.coerceIn(0L, s.durationMs)
        return (s.projectStartMs + offset).coerceIn(0L, s.projectEndMs)
    }

    /**
     * Compute the source windows of [transition]'s two entries that a bridge needs.
     *
     * The from-entry contributes the last [transition.durationMs] of its source window, and the
     * to-entry contributes the first [transition.durationMs] of its source window. All source
     * coordinates are obtained through [ProjectTransitionTimeline.Entry.sourceTimeAtOutputOffset]
     * so speed/trim are accounted for.
     */
    fun bridgeWindows(transition: ProjectTransitionTimeline.Transition): TransitionBridgeWindows {
        val from = transition.from
        val to = transition.to
        val duration = transition.durationMs.coerceAtLeast(0L)
        if (duration <= 0L) {
            return TransitionBridgeWindows(
                fromSourceStartMs = from.sourceTimeAtOutputOffset(0L),
                fromSourceEndMs = from.sourceTimeAtOutputOffset(0L),
                toSourceStartMs = to.sourceTimeAtOutputOffset(0L),
                toSourceEndMs = to.sourceTimeAtOutputOffset(0L)
            )
        }

        val fromSourceEnd = from.sourceTimeAtOutputOffset(from.durationMs)
        val fromSourceStart = from.sourceTimeAtOutputOffset(
            (from.durationMs - duration).coerceAtLeast(0L)
        )
        val toSourceStart = to.sourceTimeAtOutputOffset(0L)
        val toSourceEnd = to.sourceTimeAtOutputOffset(duration)

        return TransitionBridgeWindows(
            fromSourceStartMs = fromSourceStart,
            fromSourceEndMs = fromSourceEnd,
            toSourceStartMs = toSourceStart,
            toSourceEndMs = toSourceEnd
        )
    }

    /**
     * Build the minimal 2-entry plan used to render a single bridge offline.
     *
     * The mini plan has both entries starting at 0 and ending at [transition.durationMs], and
     * one transition covering [0, durationMs). Audio is a hard cut at the midpoint: the from
     * half uses the from-source window up to the midpoint and the to half uses the to-source
     * window from the midpoint onward. Zero-length audio segments are omitted.
     */
    fun bridgePlan(transition: ProjectTransitionTimeline.Transition): ProjectTransitionTimeline.Plan {
        val duration = transition.durationMs.coerceAtLeast(0L)
        val windows = bridgeWindows(transition)
        val from = transition.from
        val to = transition.to

        val fromEntry = ProjectTransitionTimeline.Entry(
            clip = from.clip,
            sourceStartMs = windows.fromSourceStartMs,
            sourceEndMs = windows.fromSourceEndMs,
            baseTimelineStartMs = 0L,
            timelineStartMs = 0L,
            timelineEndMs = duration
        )
        val toEntry = ProjectTransitionTimeline.Entry(
            clip = to.clip,
            sourceStartMs = windows.toSourceStartMs,
            sourceEndMs = windows.toSourceEndMs,
            baseTimelineStartMs = 0L,
            timelineStartMs = 0L,
            timelineEndMs = duration
        )

        val bridgeTransition = ProjectTransitionTimeline.Transition(
            transition = transition.transition,
            from = fromEntry,
            to = toEntry,
            startMs = 0L,
            endMs = duration
        )

        val audioSegments = ArrayList<ProjectTransitionTimeline.AudioSegment>(2)
        if (duration > 0L) {
            val mid = duration / 2L

            // From audio: [0, mid)
            if (mid > 0L) {
                val fromSourceAtMid = fromEntry.sourceTimeAtOutputOffset(mid)
                if (fromSourceAtMid > windows.fromSourceStartMs) {
                    audioSegments.add(
                        ProjectTransitionTimeline.AudioSegment(
                            entry = fromEntry,
                            timelineStartMs = 0L,
                            timelineEndMs = mid,
                            sourceStartMs = windows.fromSourceStartMs,
                            sourceEndMs = fromSourceAtMid
                        )
                    )
                }
            }

            // To audio: [mid, duration)
            if (mid < duration) {
                val toSourceAtMid = toEntry.sourceTimeAtOutputOffset(mid)
                if (windows.toSourceEndMs > toSourceAtMid) {
                    audioSegments.add(
                        ProjectTransitionTimeline.AudioSegment(
                            entry = toEntry,
                            timelineStartMs = mid,
                            timelineEndMs = duration,
                            sourceStartMs = toSourceAtMid,
                            sourceEndMs = windows.toSourceEndMs
                        )
                    )
                }
            }
        }

        return ProjectTransitionTimeline.Plan(
            entries = listOf(fromEntry, toEntry),
            transitions = listOf(bridgeTransition),
            audioSegments = audioSegments,
            durationMs = duration
        )
    }

    /**
     * Stable cache key for a bridge render.
     *
     * Covers a version, both clip ids/uris, the bridge source windows, transition type and
     * duration, output size, both clips' [MediaClip.toString] (which carries all persisted
     * fields that affect the render, including effects-relevant ones), and the effects
     * fingerprint. Any input change yields a different 64-char SHA-256 hex string.
     */
    fun cacheKey(
        transition: ProjectTransitionTimeline.Transition,
        outputWidth: Int,
        outputHeight: Int,
        effectsFingerprint: String
    ): String {
        val from = transition.from
        val to = transition.to
        val windows = bridgeWindows(transition)
        val digest = MessageDigest.getInstance("SHA-256")
        val payload = buildString {
            append(VERSION).append('|')
            append(from.clip.id).append('|')
            append(from.clip.uri.toString()).append('|')
            append(to.clip.id).append('|')
            append(to.clip.uri.toString()).append('|')
            append(windows.fromSourceStartMs).append('|')
            append(windows.fromSourceEndMs).append('|')
            append(windows.toSourceStartMs).append('|')
            append(windows.toSourceEndMs).append('|')
            append(transition.transition.type).append('|')
            append(transition.durationMs).append('|')
            append(outputWidth).append('x').append(outputHeight).append('|')
            append(from.clip.toString()).append('|')
            append(to.clip.toString()).append('|')
            append(effectsFingerprint)
        }
        return digest.digest(payload.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }


    /**
     * Hard-cut fallback tiling: same partition, but every bridge window is
     * covered by two plain Source halves split at the window midpoint
     * (from-entry tail, then to-entry head — the same midpoint hard cut
     * the bridge audio uses). This playlist can be installed IMMEDIATELY
     * on Apply with no render wait, so playback never hangs while a
     * bridge MP4 renders in the background; the finished bridge then
     * replaces only its two fallback items. Contiguous over
     * [0, plan.durationMs), no Bridge segments.
     */
    fun fallbackSegments(plan: ProjectTransitionTimeline.Plan): List<TransitionPreviewSegment> {
        val segments = partition(plan)
        if (segments.none { it is TransitionPreviewSegment.Bridge }) return segments
        val out = ArrayList<TransitionPreviewSegment>(segments.size + plan.transitions.size)
        for (seg in segments) {
            when (seg) {
                is TransitionPreviewSegment.Source -> out.add(seg)
                is TransitionPreviewSegment.Bridge -> {
                    val t = seg.transition
                    val duration = seg.durationMs
                    val mid = seg.projectStartMs + duration / 2L
                    val windows = bridgeWindows(t)
                    if (mid > seg.projectStartMs) {
                        out.add(
                            TransitionPreviewSegment.Source(
                                entry = t.from,
                                projectStartMs = seg.projectStartMs,
                                projectEndMs = mid,
                                sourceStartMs = windows.fromSourceStartMs,
                                sourceEndMs = t.from.sourceTimeAtOutputOffset(
                                    (t.from.durationMs - duration).coerceAtLeast(0L) + duration / 2L
                                )
                            )
                        )
                    }
                    if (seg.projectEndMs > mid) {
                        out.add(
                            TransitionPreviewSegment.Source(
                                entry = t.to,
                                projectStartMs = mid,
                                projectEndMs = seg.projectEndMs,
                                sourceStartMs = t.to.sourceTimeAtOutputOffset(duration / 2L),
                                sourceEndMs = windows.toSourceEndMs
                            )
                        )
                    }
                }
            }
        }
        return out.filter { it.projectEndMs > it.projectStartMs }
    }

    /**
     * Which bridges to render, nearest to the playhead first, and only
     * those near the playhead. Rendering EVERY junction serially after
     * Apply (or after any effects tweak) starved playback on device —
     * the encoder competed with the preview decoder for seconds. Far
     * junctions stay on the hard-cut fallback until the playhead nears
     * them. With <= 2 bridges all render (the common case).
     */
    fun bridgeRenderOrder(
        segments: List<TransitionPreviewSegment>,
        playheadMs: Long,
        windowAheadMs: Long = 20_000L,
        windowBehindMs: Long = 10_000L
    ): List<TransitionPreviewSegment.Bridge> {
        val bridges = segments.filterIsInstance<TransitionPreviewSegment.Bridge>()
        fun distance(b: TransitionPreviewSegment.Bridge): Long = when {
            playheadMs in b.projectStartMs until b.projectEndMs -> 0L
            playheadMs < b.projectStartMs -> b.projectStartMs - playheadMs
            else -> (playheadMs - b.projectEndMs) + 1L // passed: after upcoming at same distance
        }
        val sorted = bridges.sortedWith(compareBy({ distance(it) }, { it.projectStartMs }))
        if (bridges.size <= 2) return sorted
        val lower = playheadMs - windowBehindMs
        val upper = playheadMs + windowAheadMs
        return sorted.filter { it.projectEndMs > lower && it.projectStartMs < upper }
    }

    /**
     * Quantize a float for the bridge cache fingerprint. Slider
     * micro-tweaks (filter intensity 0.51 -> 0.52) used to change the
     * fingerprint and re-render every bridge; on a 0.05 grid they share
     * the cached bridge. Non-finite and -0.0 normalize to "0.00".
     */
    fun quantizedFingerprintPart(value: Float, step: Float = 0.05f): String {
        if (!value.isFinite() || !step.isFinite() || step <= 0f) return "0.00"
        val q = Math.round(value.toDouble() / step.toDouble()) * step.toDouble()
        val normalized = if (q == 0.0) 0.0 else q
        return String.format(Locale.US, "%.2f", normalized)
    }

    enum class BridgeSwapDecision { APPLY_NOW, DEFER_UNTIL_LEFT }

    /**
     * Swapping a finished bridge into the playlist must never rebuffer
     * the item currently playing: if the playhead is inside that
     * junction's fallback halves while playing, defer the swap until
     * playback leaves the junction. Paused swaps apply immediately
     * (caller re-seeks to the same project position).
     */
    fun bridgeSwapDecision(
        currentMediaItemIndex: Int,
        fallbackStartIndex: Int,
        fallbackItemCount: Int,
        isPlaying: Boolean
    ): BridgeSwapDecision {
        if (!isPlaying || fallbackItemCount <= 0) return BridgeSwapDecision.APPLY_NOW
        val end = fallbackStartIndex + fallbackItemCount
        return if (currentMediaItemIndex in fallbackStartIndex until end) {
            BridgeSwapDecision.DEFER_UNTIL_LEFT
        } else {
            BridgeSwapDecision.APPLY_NOW
        }
    }

    /**
     * Index range of the fallback Source half/halves covering exactly
     * [bridge]'s window in a [fallbackSegments] list, or null when the
     * bridge is already installed there / not present.
     */
    fun fallbackRangeFor(
        segments: List<TransitionPreviewSegment>,
        bridge: TransitionPreviewSegment.Bridge
    ): IntRange? {
        if (bridge.projectEndMs <= bridge.projectStartMs) return null
        val first = segments.indexOfFirst {
            it is TransitionPreviewSegment.Source && it.projectStartMs == bridge.projectStartMs
        }
        if (first < 0) return null
        var last = first
        var cursor = bridge.projectStartMs
        while (last < segments.size) {
            val seg = segments[last]
            if (seg !is TransitionPreviewSegment.Source) return null
            if (seg.projectStartMs != cursor) return null
            cursor = seg.projectEndMs
            if (cursor == bridge.projectEndMs) return first..last
            if (cursor > bridge.projectEndMs) return null
            last++
        }
        return null
    }

    /**
     * Quantize [progress] to a grid of [steps] buckets including exactly 0f and 1f.
     *
     * Used for picker UI so repeated renders don't thrash the cache for values that map to the
     * same visual state. Non-finite input is treated as 0. [steps] is coerced to at least 1.
     */
    fun quantizedPickerProgress(progress: Float, steps: Int = 24): Float {
        val safeSteps = steps.coerceAtLeast(1)
        if (!progress.isFinite()) return 0f
        val clamped = progress.coerceIn(0f, 1f)
        val quantized = (clamped * safeSteps).roundToInt().toFloat() / safeSteps.toFloat()
        return quantized.coerceIn(0f, 1f)
    }
}

/**
 * Disk cache for rendered bridge clips.
 *
 * The first render of a junction takes time (offline encode of the overlap window), so the
 * preview caches the result as MP4 under [cacheDir]/transition-segments. Subsequent previews
 * reuse the file. Renders are serialized with a [Mutex] because Media3 transformer/detector
 * resources are expensive; running many bridges in parallel risks decoder pressure.
 */
@UnstableApi
internal class TransitionSegmentCache(context: Context) {
    private val appContext: Context = context.applicationContext
    private val cacheDir: File = File(appContext.cacheDir, "transition-segments")
    private val renderMutex = Mutex()
    private val verifiedCache = ConcurrentHashMap<String, File>()
    private val failedUntilMs = ConcurrentHashMap<String, Long>()

    private val cacheDirReady get() = cacheDir.exists() && cacheDir.isDirectory

    private fun ensureCacheDir() {
        if (!cacheDirReady) {
            cacheDir.mkdirs()
        }
    }

    /**
     * Return an existing, non-empty cached bridge file for the given inputs, or null.
     */
    fun cachedBridgeFile(
        transition: ProjectTransitionTimeline.Transition,
        outputWidth: Int,
        outputHeight: Int,
        effectsFingerprint: String
    ): File? {
        val key = TransitionSegmentPlanner.cacheKey(
            transition,
            outputWidth,
            outputHeight,
            effectsFingerprint
        )
        verifiedCache[key]?.let { cached ->
            if (cached.exists() && cached.length() > 0L) return cached
            verifiedCache.remove(key)
        }
        val file = File(cacheDir, "$key.mp4")
        if (!file.exists() || file.length() <= 0L) return null
        verifiedCache[key] = file
        return file
    }

    /**
     * Return a cached bridge file, rendering and caching it if necessary.
     *
     * Rendering happens on the main looper because Media3 [Transformer] requires a Looper.
     * The transformer writes to a temp file first; only a non-empty result is atomically
     * renamed to the final path (with a copy fallback). Failures return null; the caller falls
     * back to a hard-cut source preview while export still renders the transition.
     *
     * Never throws except [kotlinx.coroutines.CancellationException].
     */
    suspend fun bridgeFile(
        transition: ProjectTransitionTimeline.Transition,
        outputWidth: Int,
        outputHeight: Int,
        previewEffectsByClipId: Map<String, List<Effect>>,
        effectsFingerprint: String
    ): File? {
        val preKey = TransitionSegmentPlanner.cacheKey(
            transition,
            outputWidth,
            outputHeight,
            effectsFingerprint
        )
        val cached = cachedBridgeFile(
            transition,
            outputWidth,
            outputHeight,
            effectsFingerprint
        )
        if (cached != null) return cached
        val now = System.currentTimeMillis()
        val retryAfter = failedUntilMs[preKey]
        if (retryAfter != null && now < retryAfter) {
            return null
        }

        return renderMutex.withLock {
            // Re-check after acquiring the lock: another coroutine may have rendered it.
            val existing = cachedBridgeFile(
                transition,
                outputWidth,
                outputHeight,
                effectsFingerprint
            )
            if (existing != null) return@withLock existing

            val key = TransitionSegmentPlanner.cacheKey(
                transition,
                outputWidth,
                outputHeight,
                effectsFingerprint
            )
            val finalFile = File(cacheDir, "$key.mp4")
            val tempFile = File(cacheDir, "$key.${System.nanoTime()}.tmp.mp4")

            ensureCacheDir()

            try {
                val plan = TransitionSegmentPlanner.bridgePlan(transition)

                // Transformer must run on a Looper thread. Use Dispatchers.Main.
                val completed = CompletableDeferred<Boolean>()
                withContext(Dispatchers.Main) {
                    val composition = buildProjectTransitionPreviewComposition(
                        context = appContext,
                        plan = plan,
                        outputWidth = outputWidth,
                        outputHeight = outputHeight,
                        previewEffectsByClipId = previewEffectsByClipId
                    )
                    val transformer = Transformer.Builder(appContext)
                        .addListener(object : Transformer.Listener {
                            override fun onCompleted(
                                composition: Composition,
                                exportResult: ExportResult
                            ) {
                                completed.complete(true)
                            }

                            override fun onError(
                                composition: Composition,
                                exportResult: ExportResult,
                                exportException: ExportException
                            ) {
                                Log.w(
                                    TAG,
                                    "Bridge render error from=${transition.from.clip.id} " +
                                        "to=${transition.to.clip.id} " +
                                        "type=${transition.transition.type} " +
                                        "size=${outputWidth}x$outputHeight",
                                    exportException
                                )
                                completed.complete(false)
                            }
                        })
                        .build()
                    try {
                        transformer.start(composition, tempFile.absolutePath)
                        val result = withTimeoutOrNull(RENDER_TIMEOUT_MS) {
                            completed.await()
                        }
                        if (result != true) {
                            // Timeout or error: stop the encoder so it
                            // cannot keep writing the temp file.
                            runCatching { transformer.cancel() }
                            completed.complete(false)
                        }
                    } catch (cancelled: CancellationException) {
                        runCatching { transformer.cancel() }
                        throw cancelled
                    }
                }

                if (!completed.isCompleted || completed.getCompleted() != true) {
                    tempFile.delete()
                    failedUntilMs[key] = System.currentTimeMillis() + FAILED_RETRY_COOLDOWN_MS
                    return@withLock null
                }

                if (!tempFile.exists() || tempFile.length() <= 0L) {
                    tempFile.delete()
                    failedUntilMs[key] = System.currentTimeMillis() + FAILED_RETRY_COOLDOWN_MS
                    return@withLock null
                }

                // Atomic rename to final. Fall back to copy+delete if rename is not possible.
                val renamed = tempFile.renameTo(finalFile)
                if (!renamed) {
                    runCatching {
                        tempFile.copyTo(finalFile, overwrite = true)
                    }
                    tempFile.delete()
                }

                if (!finalFile.exists() || finalFile.length() <= 0L) {
                    finalFile.delete()
                    return@withLock null
                }

                // Touch lastModified so pruning orders by newest first reliably.
                runCatching { finalFile.setLastModified(System.currentTimeMillis()) }
                failedUntilMs.remove(key)
                verifiedCache[key] = finalFile

                pruneCache(keepFile = finalFile)
                finalFile
            } catch (e: CancellationException) {
                tempFile.delete()
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "Bridge render failed", t)
                tempFile.delete()
                failedUntilMs[key] = System.currentTimeMillis() + FAILED_RETRY_COOLDOWN_MS
                null
            }
        }
    }

    private fun pruneCache(keepFile: File) {
        if (!cacheDirReady) return
        val files = cacheDir.listFiles() ?: return
        val candidates = files
            .filter { it.isFile && it.name.endsWith(".mp4") && it != keepFile }
            .sortedBy { it.lastModified() }

        val maxBytes = MAX_CACHE_BYTES
        var total = candidates.sumOf { it.length() } + keepFile.length()
        if (total <= maxBytes) return

        // Delete oldest first, never the keeper.
        for (f in candidates) {
            if (f == keepFile) continue
            if (total <= maxBytes) break
            val size = f.length()
            if (f.delete()) {
                verifiedCache.remove(f.nameWithoutExtension)
                total -= size
            }
        }
    }

    private companion object {
        const val TAG = "TransitionSegmentCache"
        const val RENDER_TIMEOUT_MS = 15_000L
        const val FAILED_RETRY_COOLDOWN_MS = 30_000L
        const val MAX_CACHE_BYTES = 256L * 1024L * 1024L
    }
}
