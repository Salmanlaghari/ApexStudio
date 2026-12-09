package com.apexstudio.app.domain.model

/**
 * Pure operations on timeline marker lists.
 *
 * Every function returns a list sorted by [TimelineMarker.timeMs] (then
 * [TimelineMarker.id] for determinism). Kept free of Android/Compose types
 * so marker CRUD and ripple behaviour are unit-testable on a plain JVM;
 * controllers delegate here instead of re-implementing the logic.
 */
object TimelineMarkerOps {

    fun sorted(markers: List<TimelineMarker>): List<TimelineMarker> =
        markers.sortedWith(compareBy<TimelineMarker> { it.timeMs }.thenBy { it.id })

    /** Insert [marker] (time clamped to >= 0), replacing any marker with the same id. */
    fun add(markers: List<TimelineMarker>, marker: TimelineMarker): List<TimelineMarker> {
        val clean = marker.copy(timeMs = marker.timeMs.coerceAtLeast(0L))
        return sorted(markers.filterNot { it.id == clean.id } + clean)
    }

    /**
     * Rename/recolour the marker with [id]. A blank [name] keeps the
     * existing name (the dialog never wipes a name by accident). Unknown
     * ids return the list unchanged.
     */
    fun update(
        markers: List<TimelineMarker>,
        id: String,
        name: String,
        colorArgb: Int
    ): List<TimelineMarker> = sorted(markers.map { marker ->
        if (marker.id != id) marker
        else marker.copy(
            name = name.trim().ifBlank { marker.name },
            colorArgb = colorArgb
        )
    })

    fun delete(markers: List<TimelineMarker>, id: String): List<TimelineMarker> =
        markers.filterNot { it.id == id }

    /** First marker (in sorted order) stored exactly at [timeMs], if any. */
    fun markerAtTime(markers: List<TimelineMarker>, timeMs: Long): TimelineMarker? =
        markers.firstOrNull { it.timeMs == timeMs }

    /** Next free "Marker N" label for [markers] (N starts at 1). */
    fun nextDefaultName(markers: List<TimelineMarker>): String {
        val used = markers.map { it.name }.toSet()
        var n = markers.size + 1
        while ("Marker $n" in used) n++
        return "Marker $n"
    }

    /**
     * Shift markers with content under a ripple edit.
     *
     * Markers strictly after [editPointMs] move by [deltaMs] (clamped to
     * >= 0); a marker exactly at the edit point stays — it labels the
     * boundary/start of the following content, which after the edit sits
     * at the edit point. A zero delta returns the list unchanged.
     */
    fun shiftForRipple(
        markers: List<TimelineMarker>,
        editPointMs: Long,
        deltaMs: Long
    ): List<TimelineMarker> {
        if (deltaMs == 0L) return markers
        return sorted(markers.map { marker ->
            if (marker.timeMs <= editPointMs) marker
            else marker.copy(timeMs = shiftClamped(marker.timeMs, deltaMs))
        })
    }

    private fun shiftClamped(timeMs: Long, deltaMs: Long): Long {
        if (deltaMs < 0L && timeMs < -deltaMs) return 0L
        if (deltaMs > 0L && timeMs > Long.MAX_VALUE - deltaMs) return Long.MAX_VALUE
        return (timeMs + deltaMs).coerceAtLeast(0L)
    }
}
