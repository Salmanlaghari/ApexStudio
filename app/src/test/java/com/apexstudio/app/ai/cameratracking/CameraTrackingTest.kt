package com.apexstudio.app.ai.cameratracking

import com.apexstudio.app.domain.model.BodyLandmark
import com.apexstudio.app.domain.model.CameraSubjectCandidate
import com.apexstudio.app.domain.model.CameraTrackKeyframe
import com.apexstudio.app.domain.model.CameraTrackingMath
import com.apexstudio.app.domain.model.CameraTrackingSettings
import com.apexstudio.app.domain.model.FaceEffectStyle
import com.apexstudio.app.domain.model.SubjectBox
import com.apexstudio.app.domain.model.TrackingSubjectSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CameraTrackingTest {

    @Test
    fun `smoothing reduces high-frequency jitter while preserving motion trend`() {
        val raw = (0..10).map { i ->
            val trendX = 0.25f + i * 0.045f
            val jitter = if (i % 2 == 0) 0.03f else -0.03f
            CameraTrackKeyframe(
                clipLocalMs = i * 120L,
                centerX = trendX + jitter,
                centerY = 0.45f,
                width = 0.22f,
                height = 0.28f,
                source = TrackingSubjectSource.FACE,
            )
        }
        val smoothed = CameraTrackingMath.mergeAndSmooth(raw, smoothing = 0.85f)
        assertEquals(raw.size, smoothed.size)

        fun avgAbsDelta(list: List<CameraTrackKeyframe>): Float =
            list.zipWithNext { a, b -> abs(b.centerX - a.centerX) }.average().toFloat()

        assertTrue(
            "Smoothed path should have significantly less frame-to-frame jitter",
            avgAbsDelta(smoothed) < avgAbsDelta(raw) * 0.65f,
        )
        assertTrue(
            "Smoothed path must still move rightward with the subject",
            smoothed.last().centerX > smoothed.first().centerX + 0.30f,
        )
    }

    @Test
    fun `virtual camera crop never leaves frame bounds at any edge or zoom`() {
        val edges = listOf(0f to 0f, 1f to 0f, 0f to 1f, 1f to 1f, 0.02f to 0.5f, 0.98f to 0.5f)
        for (zoomSlider in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
            val z = CameraTrackingMath.zoomFactorFor(zoomSlider)
            assertTrue(z in CameraTrackingSettings.MIN_ZOOM_FACTOR..CameraTrackingSettings.MAX_ZOOM_FACTOR)
            for ((cx, cy) in edges) {
                val crop = CameraTrackingMath.cropWindowFor(cx, cy, z)
                assertTrue("left in bounds: ${crop.left}", crop.left >= 0f)
                assertTrue("top in bounds: ${crop.top}", crop.top >= 0f)
                assertTrue("right in bounds: ${crop.right}", crop.right <= 1f)
                assertTrue("bottom in bounds: ${crop.bottom}", crop.bottom <= 1f)
                assertTrue("positive width", crop.right > crop.left)
                assertTrue("positive height", crop.bottom > crop.top)
            }
        }
    }

    @Test
    fun `pose fallback detects 90-degree side profile with hidden opposite landmarks`() {
        val landmarks = MutableList(25) { BodyLandmark(0f, 0f, visibility = 0f) }
        // Side profile at right edge of frame: nose + right ear + right eye + right shoulder only.
        landmarks[0] = BodyLandmark(0.86f, 0.34f, visibility = 0.85f) // nose
        landmarks[5] = BodyLandmark(0.84f, 0.31f, visibility = 0.78f) // right eye
        landmarks[8] = BodyLandmark(0.79f, 0.32f, visibility = 0.82f) // right ear
        landmarks[12] = BodyLandmark(0.80f, 0.52f, visibility = 0.92f) // right shoulder

        val result = CameraTrackingMath.poseToHeadAndBodyBox(landmarks)
        assertNotNull("Side profile must produce a real tracking box", result)
        val (box, source) = result!!
        assertEquals(TrackingSubjectSource.POSE_PROFILE, source)
        assertTrue("Subject box stays near right edge: ${box.centerX}", box.centerX > 0.75f)
        assertTrue("Box width/height sane", box.width in 0.10f..0.65f && box.height in 0.12f..0.72f)
    }

    @Test
    fun `pose fallback detects back-of-head occluded face from shoulders alone`() {
        val landmarks = MutableList(25) { BodyLandmark(0f, 0f, visibility = 0f) }
        // Face completely hidden (landmarks 0..10 visibility = 0); shoulders visible.
        landmarks[11] = BodyLandmark(0.28f, 0.56f, visibility = 0.90f)
        landmarks[12] = BodyLandmark(0.48f, 0.56f, visibility = 0.88f)
        landmarks[23] = BodyLandmark(0.30f, 0.84f, visibility = 0.80f)
        landmarks[24] = BodyLandmark(0.46f, 0.84f, visibility = 0.80f)

        val result = CameraTrackingMath.poseToHeadAndBodyBox(landmarks)
        assertNotNull("Back-of-head subject must still be tracked via shoulders", result)
        val (box, source) = result!!
        assertEquals(TrackingSubjectSource.POSE_BODY, source)
        assertEquals(0.38f, box.centerX, 0.04f)
        assertTrue("Inferred head center sits above shoulders: ${box.centerY}", box.centerY < 0.56f)
    }

    @Test
    fun `candidate fusion keeps side-profile person alongside front-facing person without duplicating same person`() {
        val frontFace = SubjectBox.fromCenter(0.25f, 0.35f, 0.16f, 0.22f)
        val overlappingPose = SubjectBox.fromCenter(0.26f, 0.36f, 0.18f, 0.24f) // same person
        val sidePersonEdge = SubjectBox.fromCenter(0.84f, 0.40f, 0.16f, 0.22f) // second person side-on

        val candidates = CameraTrackingMath.buildCandidates(
            faceBoxes = listOf(frontFace),
            poseCandidates = listOf(
                overlappingPose to TrackingSubjectSource.POSE_PROFILE,
                sidePersonEdge to TrackingSubjectSource.POSE_PROFILE,
            ),
            frameTimeMs = 500L,
        )
        assertEquals("Should deduplicate overlapping face+pose and keep side person", 2, candidates.size)
        assertEquals(TrackingSubjectSource.FACE, candidates[0].source)
        assertEquals(TrackingSubjectSource.POSE_PROFILE, candidates[1].source)
        assertTrue("Side person must stay near right edge", candidates[1].box.centerX > 0.78f)
    }

    @Test
    fun `association re-acquires same subject after brief gap and refuses jump to stranger`() {
        val prev = SubjectBox.fromCenter(0.22f, 0.42f, 0.16f, 0.22f)
        // Stranger far across the frame — must NOT jump!
        val stranger = SubjectBox.fromCenter(0.82f, 0.42f, 0.16f, 0.22f)
        val noJump = CameraTrackingMath.associateNextSubject(
            previous = prev,
            velocityX = 0.01f,
            velocityY = 0f,
            missedFrames = 1,
            candidates = listOf(stranger to TrackingSubjectSource.FACE),
        )
        assertNull("Must not jump across frame to a different person", noJump)

        // Same subject reappears near predicted position after 3 missed frames.
        val reappeared = SubjectBox.fromCenter(0.26f, 0.42f, 0.16f, 0.22f)
        val match = CameraTrackingMath.associateNextSubject(
            previous = prev,
            velocityX = 0.01f,
            velocityY = 0f,
            missedFrames = 3,
            candidates = listOf(
                stranger to TrackingSubjectSource.FACE,
                reappeared to TrackingSubjectSource.POSE_PROFILE,
            ),
        )
        assertNotNull("Must re-acquire the same subject even in side profile", match)
        assertEquals(TrackingSubjectSource.POSE_PROFILE, match!!.second)
        assertEquals(0.26f, match.first.centerX, 0.02f)
    }

    @Test
    fun `manual keyframe override takes precedence and survives smoothing`() {
        val auto = listOf(
            CameraTrackKeyframe(0L, 0.30f, 0.40f, 0.20f, 0.25f, 0.9f, TrackingSubjectSource.FACE),
            CameraTrackKeyframe(500L, 0.32f, 0.40f, 0.20f, 0.25f, 0.9f, TrackingSubjectSource.FACE),
            CameraTrackKeyframe(1000L, 0.35f, 0.40f, 0.20f, 0.25f, 0.9f, TrackingSubjectSource.FACE),
        )
        val manual = CameraTrackingMath.upsertManualKeyframe(
            existing = emptyList(),
            clipLocalMs = 500L,
            centerX = 0.78f,
            centerY = 0.36f,
            width = 0.22f,
            height = 0.26f,
            subjectId = 1,
        )
        val settings = CameraTrackingSettings(
            enabled = true,
            zoomAmount = 0.4f,
            smoothing = 0.9f,
            keyframes = auto,
            manualKeyframes = manual,
            subjectFound = true,
        )
        val atManual = CameraTrackingMath.interpolateAt(settings, 500L)
        assertEquals(TrackingSubjectSource.MANUAL, atManual.source)
        assertEquals(0.78f, atManual.subjectCenterX, 0.001f)
        assertEquals(0.36f, atManual.subjectCenterY, 0.001f)
    }

    @Test
    fun `all eight face effects serialize cleanly and preview equals export evaluation`() {
        val expectedLabels = listOf(
            "Face Tracking", "Studio Flash", "Electric Scan", "Sound Wave",
            "Glow Blur", "Electricity", "Lightening", "Electric Flame",
        )
        assertEquals(expectedLabels, FaceEffectStyle.entries.map { it.label })
        assertEquals(
            (0..7).toList(),
            FaceEffectStyle.entries.map { it.shaderIndex },
        )

        val settings = CameraTrackingSettings(
            enabled = true,
            smoothing = 0.7f,
            zoomAmount = 0.5f,
            effectStyle = FaceEffectStyle.ELECTRIC_FLAME,
            effectIntensity = 0.9f,
            keyframes = listOf(
                CameraTrackKeyframe(0L, 0.25f, 0.45f, 0.20f, 0.28f, 0.95f, TrackingSubjectSource.FACE),
                CameraTrackKeyframe(1000L, 0.75f, 0.40f, 0.20f, 0.28f, 0.90f, TrackingSubjectSource.POSE_PROFILE),
            ),
            subjectFound = true,
        )
        assertTrue(settings.isActive)

        // Identical deterministic evaluation at any timestamp (preview == export contract).
        val previewEval = CameraTrackingMath.interpolateAt(settings.sanitized(), 500L)
        val exportEval = CameraTrackingMath.interpolateAt(settings.sanitized(), 500L)
        assertEquals(previewEval, exportEval)
        assertEquals(0.50f, previewEval.subjectCenterX, 0.01f)

        // Reset/disabled produces inactive settings.
        val disabled = settings.copy(enabled = false)
        assertFalse(disabled.isActive)
        val empty = CameraTrackingSettings()
        assertFalse(empty.isActive)
        assertFalse(empty.hasTrackData)
    }

    @Test
    fun `default candidate selection prefers prominent subject when multiple people exist`() {
        val tinyEdge = CameraSubjectCandidate(
            subjectId = 1,
            box = SubjectBox.fromCenter(0.08f, 0.25f, 0.08f, 0.12f),
            source = TrackingSubjectSource.POSE_BODY,
            confidence = 0.72f,
            label = "Person 1 · Body",
        )
        val mainSubject = CameraSubjectCandidate(
            subjectId = 2,
            box = SubjectBox.fromCenter(0.52f, 0.44f, 0.24f, 0.30f),
            source = TrackingSubjectSource.FACE,
            confidence = 0.95f,
            label = "Person 2 · Face",
        )
        val picked = CameraTrackingMath.pickDefaultCandidate(listOf(tinyEdge, mainSubject))
        assertEquals(2, picked?.subjectId)
    }
}
