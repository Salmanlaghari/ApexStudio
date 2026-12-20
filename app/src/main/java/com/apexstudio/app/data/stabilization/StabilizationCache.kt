package com.apexstudio.app.data.stabilization

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** Availability of gyro-based stabilization for one clip source. */
enum class StabilizationAvailability {
    UNKNOWN, ANALYZING, AVAILABLE, NO_GYRO, FAILED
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
        val softwareAvailability: StabilizationAvailability =
            StabilizationAvailability.UNKNOWN,
        val softwarePath: List<SoftwarePathSample>? = null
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

    /** The correction track for [smoothness], or null unless AVAILABLE. */
    fun trackFor(clipId: String, sourceKey: String, smoothness: Float): StabilizationTrack? {
        val entry = entries[clipId] ?: return null
        if (entry.sourceKey != sourceKey) return null
        if (entry.availability != StabilizationAvailability.AVAILABLE) return null
        val path = entry.path ?: return null
        return StabilizationAnalyzer.trackFromPath(path, smoothness)
    }

    /** Software (frame-analysis) availability for one clip source. */
    fun softwareAvailability(
        clipId: String,
        sourceKey: String
    ): StabilizationAvailability {
        val entry = entries[clipId] ?: return StabilizationAvailability.UNKNOWN
        if (entry.sourceKey != sourceKey) return StabilizationAvailability.UNKNOWN
        return entry.softwareAvailability
    }

    fun isSoftwarePrepared(clipId: String, sourceKey: String): Boolean {
        val a = softwareAvailability(clipId, sourceKey)
        return a == StabilizationAvailability.AVAILABLE ||
            a == StabilizationAvailability.FAILED
    }

    /** Mode-aware correction track; SOFTWARE never needs gyro data. */
    fun trackFor(
        clipId: String,
        sourceKey: String,
        smoothness: Float,
        mode: com.apexstudio.app.domain.model.StabilizationMode
    ): StabilizationTrack? =
        if (mode == com.apexstudio.app.domain.model.StabilizationMode.SOFTWARE) {
            val entry = entries[clipId]
            if (entry == null || entry.sourceKey != sourceKey ||
                entry.softwareAvailability != StabilizationAvailability.AVAILABLE
            ) {
                null
            } else {
                entry.softwarePath?.let {
                    SoftwareStabilization.trackFromPath(it, smoothness)
                }
            }
        } else {
            trackFor(clipId, sourceKey, smoothness)
        }

    /**
     * Runs software frame analysis for the clip if not already
     * terminal for this source. [analyzer] returns the cumulative
     * content path or null on failure. Cancellable like [prepare]:
     * cancelling resets the software entry to UNKNOWN.
     */
    suspend fun prepareSoftware(
        clipId: String,
        sourceKey: String,
        analyzer: suspend () -> List<SoftwarePathSample>?
    ) {
        // If another caller (panel) already started analysis, wait
        // for it instead of returning early: export checks
        // availability right after prepareSoftware and would fail
        // closed on ANALYZING (Kilo WARNING, PR #543). Bounded wait;
        // if it ends UNKNOWN (cancelled), fall through and run here.
        var waitedMs = 0L
        while (true) {
            val state = softwareAvailability(clipId, sourceKey)
            if (state != StabilizationAvailability.ANALYZING) break
            if (waitedMs >= SOFTWARE_WAIT_TIMEOUT_MS) {
                // Stale ANALYZING with no owner: mark terminal so
                // callers fail fast instead of paying another full
                // timeout. If the original analysis later finishes
                // it overwrites this entry (Kilo SUGGESTION, #543).
                val stale = entries[clipId]?.takeIf { it.sourceKey == sourceKey }
                if (stale != null &&
                    stale.softwareAvailability == StabilizationAvailability.ANALYZING
                ) {
                    entries[clipId] = stale.copy(
                        softwareAvailability = StabilizationAvailability.FAILED,
                        softwarePath = null
                    )
                    bump()
                }
                return
            }
            kotlinx.coroutines.delay(SOFTWARE_WAIT_POLL_MS)
            waitedMs += SOFTWARE_WAIT_POLL_MS
        }
        val current = entries[clipId]
        if (current != null && current.sourceKey == sourceKey &&
            (current.softwareAvailability == StabilizationAvailability.AVAILABLE ||
                current.softwareAvailability == StabilizationAvailability.FAILED)
        ) return
        val base = current?.takeIf { it.sourceKey == sourceKey }
            ?: Entry(sourceKey, StabilizationAvailability.UNKNOWN)
        entries[clipId] = base.copy(
            softwareAvailability = StabilizationAvailability.ANALYZING
        )
        bump()
        try {
            val path = analyzer()?.takeIf { it.size >= 2 }
            val latest = entries[clipId]?.takeIf { it.sourceKey == sourceKey } ?: base
            entries[clipId] = latest.copy(
                softwareAvailability = if (path != null) {
                    StabilizationAvailability.AVAILABLE
                } else {
                    StabilizationAvailability.FAILED
                },
                softwarePath = path
            )
        } catch (e: CancellationException) {
            val latest = entries[clipId]?.takeIf { it.sourceKey == sourceKey } ?: base
            entries[clipId] = latest.copy(
                softwareAvailability = StabilizationAvailability.UNKNOWN,
                softwarePath = null
            )
            bump()
            throw e
        } catch (e: Exception) {
            val latest = entries[clipId]?.takeIf { it.sourceKey == sourceKey } ?: base
            entries[clipId] = latest.copy(
                softwareAvailability = StabilizationAvailability.FAILED,
                softwarePath = null
            )
        }
        bump()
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
        sourceProvider: suspend () -> ByteSource?
    ) {
        val current = entries[clipId]
        if (current != null && current.sourceKey == sourceKey &&
            current.availability != StabilizationAvailability.UNKNOWN
        ) return
        val base = current?.takeIf { it.sourceKey == sourceKey }
            ?: Entry(sourceKey, StabilizationAvailability.UNKNOWN)
        entries[clipId] = base.copy(availability = StabilizationAvailability.ANALYZING)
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
            val latest = entries[clipId]?.takeIf { it.sourceKey == sourceKey } ?: base
            entries[clipId] = if (path != null) {
                latest.copy(
                    availability = StabilizationAvailability.AVAILABLE,
                    path = path
                )
            } else {
                latest.copy(availability = StabilizationAvailability.NO_GYRO)
            }
        } catch (e: CancellationException) {
            val latest = entries[clipId]?.takeIf { it.sourceKey == sourceKey } ?: base
            entries[clipId] = latest.copy(
                availability = StabilizationAvailability.UNKNOWN
            )
            bump()
            throw e
        } catch (e: Exception) {
            val latest = entries[clipId]?.takeIf { it.sourceKey == sourceKey } ?: base
            entries[clipId] = latest.copy(
                availability = StabilizationAvailability.FAILED
            )
        }
        bump()
    }

    fun invalidate(clipId: String) {
        entries.remove(clipId)
        bump()
    }

    /**
     * Clears only the software entry so a FAILED frame analysis can
     * be retried (panel Retry, PR #545) without discarding a usable
     * gyro result for the same clip. [prepareSoftware] early-returns
     * on FAILED, so retry must reset it to UNKNOWN first.
     */
    fun invalidateSoftware(clipId: String, sourceKey: String) {
        val entry = entries[clipId] ?: return
        if (entry.sourceKey != sourceKey) return
        entries[clipId] = entry.copy(
            softwareAvailability = StabilizationAvailability.UNKNOWN,
            softwarePath = null
        )
        bump()
    }

    /** Test hook: installs a terminal entry without running analysis. */
    internal fun installForTest(
        clipId: String,
        sourceKey: String,
        availability: StabilizationAvailability,
        path: List<CameraOrientation>? = null
    ) {
        entries[clipId] = Entry(sourceKey, availability, path)
        bump()
    }

    /** Test hook: installs a terminal software entry. */
    internal fun installSoftwareForTest(
        clipId: String,
        sourceKey: String,
        availability: StabilizationAvailability,
        path: List<SoftwarePathSample>? = null
    ) {
        val base = entries[clipId]?.takeIf { it.sourceKey == sourceKey }
            ?: Entry(sourceKey, StabilizationAvailability.NO_GYRO)
        entries[clipId] = base.copy(
            softwareAvailability = availability,
            softwarePath = path
        )
        bump()
    }

    internal fun clearForTest() {
        entries.clear()
        bump()
    }

    private const val SOFTWARE_WAIT_POLL_MS = 100L
    private const val SOFTWARE_WAIT_TIMEOUT_MS = 180_000L
}
