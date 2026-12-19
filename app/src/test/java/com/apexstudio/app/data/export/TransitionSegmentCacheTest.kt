package com.apexstudio.app.data.export

import com.apexstudio.app.domain.model.ClipTransition
import com.apexstudio.app.domain.model.MediaClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransitionSegmentCacheTest {

    private fun mediaClip(
        id: String,
        name: String,
        uri: String,
        durationMs: Long,
        trimStartMs: Long = 0L,
        trimEndMs: Long = durationMs,
        volume: Float = 1f
    ): MediaClip = MediaClip(
        id = id,
        name = name,
        uri = uri,
        durationMs = durationMs,
        trimStartMs = trimStartMs,
        trimEndMs = trimEndMs,
        volume = volume
    )

    private fun transition(
        id: String,
        fromClipId: String,
        toClipId: String,
        type: String = "cross_dissolve",
        durationMs: Long
    ): ClipTransition = ClipTransition(
        id = id,
        fromClipId = fromClipId,
        toClipId = toClipId,
        type = type,
        durationMs = durationMs
    )

    private fun expectPositive(value: Long) {
        assertTrue("expected non-negative value, was $value", value >= 0L)
    }

    @Test
    fun `partition of no transitions covers whole project`() {
        val a = mediaClip("a", "A", "file:///a.mp4", 4000L)
        val b = mediaClip("b", "B", "file:///b.mp4", 4000L)
        val plan = ProjectTransitionTimeline.build(listOf(a, b), emptyList())
        assertEquals(8000L, plan.durationMs)
        val segments = TransitionSegmentPlanner.partition(plan)
        assertEquals(2, segments.size)
        assertTrue(segments.all { it is TransitionPreviewSegment.Source })
        assertEquals(0L, segments[0].projectStartMs)
        assertEquals(4000L, segments[0].projectEndMs)
        assertEquals(4000L, segments[1].projectStartMs)
        assertEquals(8000L, segments[1].projectEndMs)
        assertEquals(8000L, segments.sumOf { it.durationMs })
    }

    @Test
    fun `partition with two clips clamps transition to half of each clip`() {
        val a = mediaClip("a", "A", "file:///a.mp4", 4000L)
        val b = mediaClip("b", "B", "file:///b.mp4", 4000L)

        val plan = ProjectTransitionTimeline.build(
            listOf(a, b),
            listOf(transition("t1", "a", "b", durationMs = 1000L))
        )

        assertEquals(7000L, plan.durationMs)
        assertEquals(1, plan.transitions.size)

        val transitionEntry = plan.transitions.single()
        assertEquals(3000L, transitionEntry.startMs)
        assertEquals(4000L, transitionEntry.endMs)

        val segments = TransitionSegmentPlanner.partition(plan)
        assertEquals(3, segments.size)

        assertTrue(segments[0] is TransitionPreviewSegment.Source)
        assertEquals(0L, segments[0].projectStartMs)
        assertEquals(3000L, segments[0].projectEndMs)

        assertTrue(segments[1] is TransitionPreviewSegment.Bridge)
        assertEquals(3000L, segments[1].projectStartMs)
        assertEquals(4000L, segments[1].projectEndMs)

        assertTrue(segments[2] is TransitionPreviewSegment.Source)
        assertEquals(4000L, segments[2].projectStartMs)
        assertEquals(7000L, segments[2].projectEndMs)

        assertEquals(7000L, segments.last().projectEndMs)
    }

    @Test
    fun `partition with three clips preserves expected entries and segments`() {
        val a = mediaClip("a", "A", "file:///a.mp4", 4000L)
        val b = mediaClip("b", "B", "file:///b.mp4", 4000L)
        val c = mediaClip("c", "C", "file:///c.mp4", 4000L)

        val plan = ProjectTransitionTimeline.build(
            listOf(a, b, c),
            listOf(
                transition("t1", "a", "b", durationMs = 1000L),
                transition("t2", "b", "c", durationMs = 1000L)
            )
        )

        assertEquals(10000L, plan.durationMs)
        assertEquals(3, plan.entries.size)
        assertEquals(2, plan.transitions.size)

        assertEquals(0L, plan.entries[0].timelineStartMs)
        assertEquals(4000L, plan.entries[0].timelineEndMs)

        assertEquals(3000L, plan.entries[1].timelineStartMs)
        assertEquals(7000L, plan.entries[1].timelineEndMs)

        assertEquals(6000L, plan.entries[2].timelineStartMs)
        assertEquals(10000L, plan.entries[2].timelineEndMs)

        val t1 = plan.transitions[0]
        assertEquals(3000L, t1.startMs)
        assertEquals(4000L, t1.endMs)

        val t2 = plan.transitions[1]
        assertEquals(6000L, t2.startMs)
        assertEquals(7000L, t2.endMs)

        val segments = TransitionSegmentPlanner.partition(plan)
        assertEquals(5, segments.size)

        assertTrue(segments[0] is TransitionPreviewSegment.Source)
        assertEquals(0L, segments[0].projectStartMs)
        assertEquals(3000L, segments[0].projectEndMs)

        assertTrue(segments[1] is TransitionPreviewSegment.Bridge)
        assertEquals(3000L, segments[1].projectStartMs)
        assertEquals(4000L, segments[1].projectEndMs)

        assertTrue(segments[2] is TransitionPreviewSegment.Source)
        assertEquals(4000L, segments[2].projectStartMs)
        assertEquals(6000L, segments[2].projectEndMs)

        assertTrue(segments[3] is TransitionPreviewSegment.Bridge)
        assertEquals(6000L, segments[3].projectStartMs)
        assertEquals(7000L, segments[3].projectEndMs)

        assertTrue(segments[4] is TransitionPreviewSegment.Source)
        assertEquals(7000L, segments[4].projectStartMs)
        assertEquals(10000L, segments[4].projectEndMs)

        assertEquals(10000L, segments.last().projectEndMs)
    }

    @Test
    fun `short middle clip clamps transitions and segments remain valid`() {
        val a = mediaClip("a", "A", "file:///a.mp4", 4000L)
        val b = mediaClip(
            id = "b",
            name = "B",
            uri = "file:///b.mp4",
            durationMs = 20000L,
            trimStartMs = 0L,
            trimEndMs = 200L
        )
        val c = mediaClip("c", "C", "file:///c.mp4", 4000L)

        val plan = ProjectTransitionTimeline.build(
            listOf(a, b, c),
            listOf(
                transition("t1", "a", "b", durationMs = 1000L),
                transition("t2", "b", "c", durationMs = 1000L)
            )
        )

        assertEquals(3, plan.entries.size)
        assertEquals(2, plan.transitions.size)

        val middleEntry = plan.entries[1]
        assertEquals(200L, middleEntry.durationMs)
        assertTrue(middleEntry.timelineEndMs > middleEntry.timelineStartMs)

        val t1 = plan.transitions[0]
        val t2 = plan.transitions[1]

        assertTrue("t1 must not be zero length", t1.durationMs > 0L)
        assertTrue("t2 must not be zero length", t2.durationMs > 0L)

        assertTrue("plan must start at 0", plan.entries.first().timelineStartMs == 0L)
        assertEquals(plan.durationMs, plan.entries.last().timelineEndMs)

        val segments = TransitionSegmentPlanner.partition(plan)
        assertTrue(segments.isNotEmpty())
        assertTrue(segments.none { it.projectStartMs >= it.projectEndMs })

        assertEquals(0L, segments.first().projectStartMs)
        assertEquals(plan.durationMs, segments.last().projectEndMs)

        assertEquals(
            plan.durationMs,
            segments.fold(0L) { acc, segment ->
                assertEquals(acc, segment.projectStartMs)
                segment.projectEndMs
            }
        )
    }

    @Test
    fun `playlist mapping clamps out of range and returns null for empty segments`() {
        val a = mediaClip("a", "A", "file:///a.mp4", 4000L)
        val b = mediaClip("b", "B", "file:///b.mp4", 4000L)

        val plan = ProjectTransitionTimeline.build(
            listOf(a, b),
            listOf(transition("t1", "a", "b", durationMs = 1000L))
        )

        val segments = TransitionSegmentPlanner.partition(plan)

        val position = TransitionSegmentPlanner.projectToPlaylist(segments, 0L)
        assertNotNull(position)
        assertEquals(0, position!!.index)
        expectPositive(position.offsetMs)

        val aboveTotal = TransitionSegmentPlanner.projectToPlaylist(segments, plan.durationMs + 1000L)
        assertNotNull(aboveTotal)
        assertEquals(segments.size - 1, aboveTotal!!.index)
        assertEquals(plan.durationMs, TransitionSegmentPlanner.playlistToProjectMs(segments, aboveTotal.index, aboveTotal.offsetMs))

        val negative = TransitionSegmentPlanner.projectToPlaylist(segments, -1000L)
        assertNotNull(negative)
        assertEquals(0, negative!!.index)
        assertEquals(0L, negative.offsetMs)
        assertEquals(0L, TransitionSegmentPlanner.playlistToProjectMs(segments, negative.index, negative.offsetMs))

        val emptySegments = emptyList<TransitionPreviewSegment>()
        assertNull(TransitionSegmentPlanner.projectToPlaylist(emptySegments, 0L))
    }

    @Test
    fun `bridge plan uses hard cut audio at midpoint and spans full duration`() {
        val fromClip = mediaClip(
            id = "from",
            name = "From",
            uri = "file:///from.mp4",
            durationMs = 20000L,
            trimStartMs = 2000L,
            trimEndMs = 6000L
        )
        val toClip = mediaClip(
            id = "to",
            name = "To",
            uri = "file:///to.mp4",
            durationMs = 20000L,
            trimStartMs = 10000L,
            trimEndMs = 14000L
        )

        val plan = ProjectTransitionTimeline.build(
            listOf(fromClip, toClip),
            listOf(transition("t1", "from", "to", durationMs = 1000L))
        )

        val transition = plan.transitions.single()
        val bridge = TransitionSegmentPlanner.bridgePlan(transition)

        assertEquals(1000L, bridge.durationMs)
        assertEquals(2, bridge.entries.size)

        bridge.entries.forEach { entry ->
            assertEquals(0L, entry.timelineStartMs)
            assertEquals(1000L, entry.timelineEndMs)
            assertEquals(1000L, entry.durationMs)
        }

        assertEquals(1, bridge.transitions.size)
        val bridgeTransition = bridge.transitions.single()
        assertEquals(0L, bridgeTransition.startMs)
        assertEquals(1000L, bridgeTransition.endMs)
        assertEquals(1000L, bridgeTransition.durationMs)

        assertEquals(2, bridge.audioSegments.size)

        val first = bridge.audioSegments[0]
        assertEquals(0L, first.timelineStartMs)
        assertEquals(500L, first.timelineEndMs)
        assertEquals(5000L, first.sourceStartMs)
        assertEquals(5500L, first.sourceEndMs)

        val second = bridge.audioSegments[1]
        assertEquals(500L, second.timelineStartMs)
        assertEquals(1000L, second.timelineEndMs)
        assertEquals(10500L, second.sourceStartMs)
        assertEquals(11000L, second.sourceEndMs)
    }

    @Test
    fun `cache key changes with transition type`() {
        val a = mediaClip("a", "A", "file:///a.mp4", 4000L)
        val b = mediaClip("b", "B", "file:///b.mp4", 4000L)

        val plan = ProjectTransitionTimeline.build(
            listOf(a, b),
            listOf(transition("t1", "a", "b", type = "wipe_left", durationMs = 1000L))
        )

        val transition = plan.transitions.single()
        val key = TransitionSegmentPlanner.cacheKey(transition, 1920, 1080, "fp-1")

        assertEquals(64, key.length)
        assertTrue(key.all { it in '0'..'9' || it in 'a'..'f' })

        val otherPlan = ProjectTransitionTimeline.build(
            listOf(a, b),
            listOf(transition("t1", "a", "b", type = "wipe_right", durationMs = 1000L))
        )
        val otherTransition = otherPlan.transitions.single()

        assertTrue(TransitionSegmentPlanner.cacheKey(transition, 1920, 1080, "fp-1") != TransitionSegmentPlanner.cacheKey(otherTransition, 1920, 1080, "fp-1"))
    }

    @Test
    fun `cache key changes with duration`() {
        val a = mediaClip("a", "A", "file:///a.mp4", 4000L)
        val b = mediaClip("b", "B", "file:///b.mp4", 4000L)

        val plan1 = ProjectTransitionTimeline.build(
            listOf(a, b),
            listOf(transition("t1", "a", "b", durationMs = 1000L))
        )
        val plan2 = ProjectTransitionTimeline.build(
            listOf(a, b),
            listOf(transition("t1", "a", "b", durationMs = 1500L))
        )

        val key1 = TransitionSegmentPlanner.cacheKey(plan1.transitions.single(), 1920, 1080, "fp-1")
        val key2 = TransitionSegmentPlanner.cacheKey(plan2.transitions.single(), 1920, 1080, "fp-1")

        assertTrue(key1 != key2)
    }

    @Test
    fun `cache key changes with output size`() {
        val a = mediaClip("a", "A", "file:///a.mp4", 4000L)
        val b = mediaClip("b", "B", "file:///b.mp4", 4000L)

        val plan = ProjectTransitionTimeline.build(
            listOf(a, b),
            listOf(transition("t1", "a", "b", durationMs = 1000L))
        )
        val transition = plan.transitions.single()

        val key1 = TransitionSegmentPlanner.cacheKey(transition, 1920, 1080, "fp-1")
        val key2 = TransitionSegmentPlanner.cacheKey(transition, 1280, 720, "fp-1")

        assertTrue(key1 != key2)
    }

    @Test
    fun `cache key changes with effects fingerprint`() {
        val a = mediaClip("a", "A", "file:///a.mp4", 4000L)
        val b = mediaClip("b", "B", "file:///b.mp4", 4000L)

        val plan = ProjectTransitionTimeline.build(
            listOf(a, b),
            listOf(transition("t1", "a", "b", durationMs = 1000L))
        )
        val transition = plan.transitions.single()

        val key1 = TransitionSegmentPlanner.cacheKey(transition, 1920, 1080, "fp-1")
        val key2 = TransitionSegmentPlanner.cacheKey(transition, 1920, 1080, "fp-2")

        assertTrue(key1 != key2)
    }

    @Test
    fun `cache key changes with clip uri`() {
        val a1 = mediaClip("a", "A", "file:///a.mp4", 4000L)
        val b1 = mediaClip("b", "B", "file:///b.mp4", 4000L)
        val a2 = mediaClip("a", "A", "file:///a-alt.mp4", 4000L)
        val b2 = mediaClip("b", "B", "file:///b.mp4", 4000L)

        val plan1 = ProjectTransitionTimeline.build(
            listOf(a1, b1),
            listOf(transition("t1", "a", "b", durationMs = 1000L))
        )
        val plan2 = ProjectTransitionTimeline.build(
            listOf(a2, b2),
            listOf(transition("t1", "a", "b", durationMs = 1000L))
        )

        val key1 = TransitionSegmentPlanner.cacheKey(plan1.transitions.single(), 1920, 1080, "fp-1")
        val key2 = TransitionSegmentPlanner.cacheKey(plan2.transitions.single(), 1920, 1080, "fp-1")

        assertTrue(key1 != key2)
    }

    @Test
    fun `cache key changes with clip volume`() {
        val a1 = mediaClip("a", "A", "file:///a.mp4", 4000L, volume = 1f)
        val b1 = mediaClip("b", "B", "file:///b.mp4", 4000L, volume = 1f)
        val a2 = mediaClip("a", "A", "file:///a.mp4", 4000L, volume = 0.5f)
        val b2 = mediaClip("b", "B", "file:///b.mp4", 4000L, volume = 1f)

        val plan1 = ProjectTransitionTimeline.build(
            listOf(a1, b1),
            listOf(transition("t1", "a", "b", durationMs = 1000L))
        )
        val plan2 = ProjectTransitionTimeline.build(
            listOf(a2, b2),
            listOf(transition("t1", "a", "b", durationMs = 1000L))
        )

        val key1 = TransitionSegmentPlanner.cacheKey(plan1.transitions.single(), 1920, 1080, "fp-1")
        val key2 = TransitionSegmentPlanner.cacheKey(plan2.transitions.single(), 1920, 1080, "fp-1")

        assertTrue(key1 != key2)
    }

    @Test
    fun `bridge windows use exact overlap source times`() {
        val fromClip = mediaClip(
            id = "from", name = "From", uri = "file:///from.mp4",
            durationMs = 20000L, trimStartMs = 2000L, trimEndMs = 6000L
        )
        val toClip = mediaClip(
            id = "to", name = "To", uri = "file:///to.mp4",
            durationMs = 20000L, trimStartMs = 10000L, trimEndMs = 14000L
        )
        val plan = ProjectTransitionTimeline.build(
            listOf(fromClip, toClip),
            listOf(transition("t1", "from", "to", durationMs = 1000L))
        )
        val windows = TransitionSegmentPlanner.bridgeWindows(plan.transitions.single())
        assertEquals(5000L, windows.fromSourceStartMs)
        assertEquals(6000L, windows.fromSourceEndMs)
        assertEquals(10000L, windows.toSourceStartMs)
        assertEquals(11000L, windows.toSourceEndMs)
    }

    @Test
    fun `playlist mapping round trips at segment boundaries`() {
        val a = mediaClip("a", "A", "file:///a.mp4", 4000L)
        val b = mediaClip("b", "B", "file:///b.mp4", 4000L)
        val plan = ProjectTransitionTimeline.build(
            listOf(a, b),
            listOf(transition("t1", "a", "b", durationMs = 1000L))
        )
        val segments = TransitionSegmentPlanner.partition(plan)
        for (projectMs in listOf(0L, 2999L, 3000L, 3500L, 4000L, 6999L, 7000L)) {
            val position = TransitionSegmentPlanner.projectToPlaylist(segments, projectMs)
            assertNotNull(position)
            assertEquals(
                projectMs,
                TransitionSegmentPlanner.playlistToProjectMs(
                    segments, position!!.index, position.offsetMs
                )
            )
        }
        // Bridge start is the bridge segment at offset 0; bridge end is
        // the next source segment at offset 0 (half-open windows).
        assertEquals(1, TransitionSegmentPlanner.projectToPlaylist(segments, 3000L)!!.index)
        assertEquals(2, TransitionSegmentPlanner.projectToPlaylist(segments, 4000L)!!.index)
    }

    @Test
    fun `quantized picker progress snaps to grid`() {
        val steps = 24
        val expected = 0.5f
        val actual = TransitionSegmentPlanner.quantizedPickerProgress(expected, steps)

        assertEquals(expected, actual, 0.0001f)

        val gridValues = listOf(0f, 0.1f, 0.25f, 0.3333333f, 0.5f, 0.75f, 0.9f, 1f)
        gridValues.forEach { progress ->
            val quantized = TransitionSegmentPlanner.quantizedPickerProgress(progress, steps)
            val expectedGrid = (kotlin.math.round(progress * steps) / steps).toFloat()
            assertEquals(expectedGrid, quantized, 0.0001f)
        }
    }

    @Test
    fun `fallback segments tile contiguously with midpoint hard cut and no bridges`() {
        val a = mediaClip("a", "A", "file:///a.mp4", 4000L)
        val b = mediaClip("b", "B", "file:///b.mp4", 4000L)
        val c = mediaClip("c", "C", "file:///c.mp4", 4000L)
        val plan = ProjectTransitionTimeline.build(
            listOf(a, b, c),
            listOf(
                transition("t1", "a", "b", durationMs = 1000L),
                transition("t2", "b", "c", durationMs = 1000L)
            )
        )
        val segments = TransitionSegmentPlanner.fallbackSegments(plan)
        assertTrue(segments.none { it is TransitionPreviewSegment.Bridge })
        var cursor = 0L
        for (seg in segments) {
            assertEquals(cursor, seg.projectStartMs)
            assertTrue(seg.durationMs > 0L)
            cursor = seg.projectEndMs
        }
        assertEquals(plan.durationMs, cursor)
        // First junction window is 3000..4000, hard cut at 3500:
        // from-half is clip a's tail, to-half is clip b's head.
        val fromHalf = segments.filterIsInstance<TransitionPreviewSegment.Source>()
            .first { it.projectStartMs == 3000L }
        val toHalf = segments.filterIsInstance<TransitionPreviewSegment.Source>()
            .first { it.projectStartMs == 3500L }
        assertEquals("a", fromHalf.entry.clip.id)
        assertEquals(3500L, fromHalf.projectEndMs)
        assertEquals(3000L, fromHalf.sourceStartMs)
        assertEquals(3500L, fromHalf.sourceEndMs)
        assertEquals("b", toHalf.entry.clip.id)
        assertEquals(4000L, toHalf.projectEndMs)
        assertEquals(500L, toHalf.sourceStartMs)
        assertEquals(1000L, toHalf.sourceEndMs)
    }

    @Test
    fun `fallback segments without transitions equal partition`() {
        val a = mediaClip("a", "A", "file:///a.mp4", 4000L)
        val b = mediaClip("b", "B", "file:///b.mp4", 4000L)
        val plan = ProjectTransitionTimeline.build(listOf(a, b), emptyList())
        assertEquals(
            TransitionSegmentPlanner.partition(plan),
            TransitionSegmentPlanner.fallbackSegments(plan)
        )
    }

    @Test
    fun `bridge render order is nearest first and windowed on long timelines`() {
        val clips = (0..5).map { mediaClip("c$it", "C$it", "file:///c$it.mp4", 10_000L) }
        val transitions = (0..4).map {
            transition("t$it", "c$it", "c${it + 1}", durationMs = 1000L)
        }
        val plan = ProjectTransitionTimeline.build(clips, transitions)
        val segments = TransitionSegmentPlanner.partition(plan)
        // Playhead at 0: only junctions inside the 20s ahead window render;
        // far junctions must NOT render on Apply.
        val order = TransitionSegmentPlanner.bridgeRenderOrder(segments, playheadMs = 0L)
        assertEquals(listOf(9000L, 18_000L), order.map { it.projectStartMs })
        // Playhead near the third junction: it renders first.
        val nearThird = TransitionSegmentPlanner.bridgeRenderOrder(
            segments, playheadMs = 26_500L
        )
        assertEquals(27_000L, nearThird.first().projectStartMs)
    }

    @Test
    fun `bridge render order returns all bridges when two or fewer`() {
        val a = mediaClip("a", "A", "file:///a.mp4", 4000L)
        val b = mediaClip("b", "B", "file:///b.mp4", 4000L)
        val c = mediaClip("c", "C", "file:///c.mp4", 4000L)
        val plan = ProjectTransitionTimeline.build(
            listOf(a, b, c),
            listOf(
                transition("t1", "a", "b", durationMs = 1000L),
                transition("t2", "b", "c", durationMs = 1000L)
            )
        )
        val segments = TransitionSegmentPlanner.partition(plan)
        // Playhead past both: both still render, nearest (second) first.
        val order = TransitionSegmentPlanner.bridgeRenderOrder(segments, playheadMs = 9000L)
        assertEquals(2, order.size)
        assertEquals(6000L, order.first().projectStartMs)
    }

    @Test
    fun `quantized fingerprint buckets slider micro tweaks`() {
        assertEquals(
            TransitionSegmentPlanner.quantizedFingerprintPart(0.51f),
            TransitionSegmentPlanner.quantizedFingerprintPart(0.52f)
        )
        assertEquals("0.50", TransitionSegmentPlanner.quantizedFingerprintPart(0.51f))
        assertEquals("0.55", TransitionSegmentPlanner.quantizedFingerprintPart(0.53f))
        assertEquals("0.00", TransitionSegmentPlanner.quantizedFingerprintPart(-0.0f))
        assertEquals("0.00", TransitionSegmentPlanner.quantizedFingerprintPart(Float.NaN))
        assertEquals(
            "0.00",
            TransitionSegmentPlanner.quantizedFingerprintPart(Float.POSITIVE_INFINITY)
        )
    }

    @Test
    fun `bridge swap defers only while playing inside the fallback halves`() {
        val defer = TransitionSegmentPlanner.BridgeSwapDecision.DEFER_UNTIL_LEFT
        val now = TransitionSegmentPlanner.BridgeSwapDecision.APPLY_NOW
        assertEquals(now, TransitionSegmentPlanner.bridgeSwapDecision(0, 2, 2, true))
        assertEquals(defer, TransitionSegmentPlanner.bridgeSwapDecision(2, 2, 2, true))
        assertEquals(defer, TransitionSegmentPlanner.bridgeSwapDecision(3, 2, 2, true))
        assertEquals(now, TransitionSegmentPlanner.bridgeSwapDecision(4, 2, 2, true))
        assertEquals(now, TransitionSegmentPlanner.bridgeSwapDecision(2, 2, 2, false))
        assertEquals(now, TransitionSegmentPlanner.bridgeSwapDecision(2, 2, 0, true))
    }

    @Test
    fun `fallback range finds the two halves and is null once bridge installed`() {
        val a = mediaClip("a", "A", "file:///a.mp4", 4000L)
        val b = mediaClip("b", "B", "file:///b.mp4", 4000L)
        val plan = ProjectTransitionTimeline.build(
            listOf(a, b),
            listOf(transition("t1", "a", "b", durationMs = 1000L))
        )
        val bridge = TransitionSegmentPlanner.partition(plan)
            .filterIsInstance<TransitionPreviewSegment.Bridge>().single()
        val fallback = TransitionSegmentPlanner.fallbackSegments(plan)
        val range = TransitionSegmentPlanner.fallbackRangeFor(fallback, bridge)
        assertNotNull(range)
        assertEquals(2, range!!.count())
        assertEquals(3000L, fallback[range.first].projectStartMs)
        assertEquals(4000L, fallback[range.last].projectEndMs)
        assertNull(
            TransitionSegmentPlanner.fallbackRangeFor(
                TransitionSegmentPlanner.partition(plan), bridge
            )
        )
    }
}
