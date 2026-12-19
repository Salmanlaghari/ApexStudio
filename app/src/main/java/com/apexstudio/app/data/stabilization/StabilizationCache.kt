package com.apexstudio.app.data.stabilization

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Availability of stabilization for one clip source. NO_GYRO is the
 * legacy terminal value for "analysis found nothing usable" — since
 * the software fallback landed it means gyro AND frame-motion
 * analysis both failed, not merely that gyro metadata is absent.
 */
enum class StabilizationAvailability {
    UNKNOWN, ANALYZING, AVAILABLE, NO_GYRO, FAILED
}

/** Which analysis produced the cached track. */
enum class StabilizationMode {
    GYRO, SOFTWARE
}

/**
 * Runtime-only cache of gyro analysis results, keyed by clip id +
 * source URI (the BeautyFaceCache pattern — never serialized).
 *
 * The expensive work (MP4 scan + GPMF parse + integration) runs once
 * per source and stores the integrated camera path; the correction
 * track for a given smoothness is cheap pure math recomputed on
 * demand, so slider changes never re-read the file.
 *
 * Analysis is cancellable: [prepare] runs in the caller's coroutine
 * (a viewModelScope / LaunchedEffect job); cancelling that job leaves
 * the entry UNKNOWN with no partial data.
 */
object StabilizationCache {

    private data class Entry(
        val sourceKey: String,
        val availability: StabilizationAvailability,
        val path: List<CameraOrientation>? = null,
        val mode: StabilizationMode? = null,
        val motionPath: List<MotionPathPoint>? = null
    )

    private val entries = ConcurrentHashMap<String, Entry>()

    /** Bumped on every entry change so Compose UI can observe the cache. */
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version

    private fun bump() {
        _version.value = _version.value + 1
    }

    fun availability(clipId: String, sourceKey: String): StabilizationAvailability {
        val entry = entries[clipId] ?: return StabilizationAvailability.UNKNOWN
        if (entry.sourceKey != sourceKey) return StabilizationAvailability.UNKNOWN
        return entry.availability
    }

    fun isPrepared(clipId: String, sourceKey: String): Boolean {
        val a = availability(clipId, sourceKey)
        return a == StabilizationAvailability.AVAILABLE || a == StabilizationAvailability.NO_GYRO ||
            a == StabilizationAvailability.FAILED
    }

    /** Which analysis produced the cached track, or null unless AVAILABLE. */
    fun modeFor(clipId: String, sourceKey: String): StabilizationMode? {
        val entry = entries[clipId] ?: return null
        if (entry.sourceKey != sourceKey) return null
        if (entry.availability != StabilizationAvailability.AVAILABLE) return null
        return entry.mode
    }

    /** The correction track for [smoothness], or null unless AVAILABLE. */
    fun trackFor(clipId: String, sourceKey: String, smoothness: Float): StabilizationTrack? {
        val entry = entries[clipId] ?: return null
        if (entry.sourceKey != sourceKey) return null
        if (entry.availability != StabilizationAvailability.AVAILABLE) return null
        return when (entry.mode) {
            StabilizationMode.SOFTWARE -> entry.motionPath?.let {
                MotionStabilizationAnalyzer.trackFromPath(it, smoothness)
            }
            else -> entry.path?.let { StabilizationAnalyzer.trackFromPath(it, smoothness) }
        }
    }

    /**
     * Runs analysis for the clip if not already terminal for this
     * source. [sourceProvider] opens the byte source (and owns closing
     * it). Suspends until analysis completes; cancellation propagates
     * and resets the entry to UNKNOWN.
     */
    suspend fun prepare(
        clipId: String,
        sourceKey: String,
        parser: GyroTrackParser = GpmfGyroTrackParser(),
        softwareFallback: (suspend () -> List<MotionPathPoint>?)? = null,
        sourceProvider: suspend () -> ByteSource?
    ) {
        val current = entries[clipId]
        if (current != null && current.sourceKey == sourceKey &&
            current.availability != StabilizationAvailability.UNKNOWN
        ) return
        entries[clipId] = Entry(sourceKey, StabilizationAvailability.ANALYZING)
        bump()
        try {
            val path = withContext(Dispatchers.IO) {
                val source = sourceProvider() ?: return@withContext null
                val job = currentCoroutineContext()[kotlinx.coroutines.Job]
                val samples = try {
                    parser.parse(source) { job?.isActive == true }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                } finally {
                    (source as? java.io.Closeable)?.close()
                }
                if (samples == null) return@withContext null
                withContext(Dispatchers.Default) {
                    StabilizationAnalyzer.integratePath(samples).takeIf { it.size >= 2 }
                }
            }
            entries[clipId] = if (path != null) {
                Entry(
                    sourceKey, StabilizationAvailability.AVAILABLE, path,
                    mode = StabilizationMode.GYRO
                )
            } else {
                // Gyro metadata nahi mila (aam phone video) — software
                // frame-motion analysis chalao taake stabilization har
                // video par kaam kare (Prince, 19 Dec 2026).
                val motionPath = try {
                    softwareFallback?.invoke()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
                if (motionPath != null && motionPath.size >= 2) {
                    Entry(
                        sourceKey, StabilizationAvailability.AVAILABLE,
                        mode = StabilizationMode.SOFTWARE, motionPath = motionPath
                    )
                } else {
                    Entry(sourceKey, StabilizationAvailability.NO_GYRO)
                }
            }
        } catch (e: CancellationException) {
            entries[clipId] = Entry(sourceKey, StabilizationAvailability.UNKNOWN)
            bump()
            throw e
        } catch (e: Exception) {
            entries[clipId] = Entry(sourceKey, StabilizationAvailability.FAILED)
        }
        bump()
    }

    fun invalidate(clipId: String) {
        entries.remove(clipId)
        bump()
    }

    /** Test hook: installs a terminal entry without running analysis. */
    internal fun installForTest(
        clipId: String,
        sourceKey: String,
        availability: StabilizationAvailability,
        path: List<CameraOrientation>? = null,
        mode: StabilizationMode? = null,
        motionPath: List<MotionPathPoint>? = null
    ) {
        entries[clipId] = Entry(sourceKey, availability, path, mode, motionPath)
        bump()
    }

    internal fun clearForTest() {
        entries.clear()
        bump()
    }
}
