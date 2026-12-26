package com.apexstudio.app.ui.screens.colortools

import com.apexstudio.app.data.color.ColorStudioGrade
import com.apexstudio.app.data.color.ColorStudioLut
import com.apexstudio.app.data.color.toLutTexture
import com.apexstudio.app.domain.model.ColorWheelVector
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorVideoExporterTest {
    @Test fun sharedLutAndSharpnessAreComposedIntoTheStandaloneVideoFilter() {
        assertEquals(
            "format=yuv420p,lut3d=file=/tmp/grade.cube:interp=trilinear",
            ColorVideoExporter.buildVideoFilter("/tmp/grade.cube", ColorStudioGrade())
        )
        // Already yuv420p: no no-op conversion step (Kilo suggestion).
        assertEquals(
            "lut3d=file=/tmp/grade.cube:interp=trilinear",
            ColorVideoExporter.buildVideoFilter("/tmp/grade.cube", ColorStudioGrade(), "yuv420p")
        )
        assertEquals(
            "format=yuv420p,lut3d=file=/tmp/grade.cube:interp=trilinear,format=gbrp," +
                "convolution=0m='0 -0.240 0 -0.240 1.960 -0.240 0 -0.240 0':" +
                "1m='0 -0.240 0 -0.240 1.960 -0.240 0 -0.240 0':" +
                "2m='0 -0.240 0 -0.240 1.960 -0.240 0 -0.240 0':" +
                "0rdiv=1:1rdiv=1:2rdiv=1,format=yuv420p",
            ColorVideoExporter.buildVideoFilter("/tmp/grade.cube", ColorStudioGrade(sharpness = 1f))
        )
    }

    @Test fun acceptsOnlyExplicitlyVerifiedSdrEightBitFormats() {
        assertTrue(ColorVideoExporter.isVerifiedSdr8Bit("yuv420p", "bt709"))
        assertTrue(ColorVideoExporter.isVerifiedSdr8Bit("NV12", "IEC61966-2-1"))
        assertFalse(ColorVideoExporter.isVerifiedSdr8Bit("yuv420p10le", "bt709"))
        assertFalse(ColorVideoExporter.isVerifiedSdr8Bit("yuv420p", "smpte2084"))
        assertFalse(ColorVideoExporter.isVerifiedSdr8Bit("yuv420p", "unknown"))
    }

    @Test fun cancellationDrainIsBoundedAndLateNativeCompletionCleansStagedFiles() = runBlocking {
        val stagedInput = File.createTempFile("color_test_", ".media").apply { writeText("staged") }
        val lease = ColorVideoExporter.NativeFileLease().apply { register(stagedInput) }
        var completion: ((String?, Throwable?) -> Unit)? = null
        val cancelCalls = AtomicInteger()
        val drainTimedOut = AtomicBoolean(false)
        val job = launch {
            try {
                ColorVideoExporter.executeCancellableNativeSession<String>(
                    startSession = { onComplete -> completion = onComplete; 18L },
                    cancelSession = { id -> assertEquals(18L, id); cancelCalls.incrementAndGet() },
                    onNativeFinished = lease::markNativeFinished,
                    drainTimeoutMillis = 25L,
                    onDrainTimeout = { drainTimedOut.set(true) }
                )
            } finally {
                lease.requestCleanup()
            }
        }
        try {
            yield()
            job.cancelAndJoin()
            assertEquals(1, cancelCalls.get())
            assertTrue("Cancellation should finish after the bounded drain", drainTimedOut.get())
            assertTrue("Native input must remain until FFmpeg signals completion", stagedInput.isFile)
            assertNotNull(completion)
            completion!!.invoke("stopped", null)
            assertFalse("Late native completion should release staged inputs", stagedInput.exists())
        } finally {
            lease.markNativeFinished()
            lease.requestCleanup()
            stagedInput.delete()
        }
    }

    @Test fun cancellationDrainReturnsImmediatelyWhenNativeCallbackArrives() = runBlocking {
        val stagedInput = File.createTempFile("color_test_", ".media").apply { writeText("staged") }
        val lease = ColorVideoExporter.NativeFileLease().apply { register(stagedInput) }
        var completion: ((String?, Throwable?) -> Unit)? = null
        val cancelCalls = AtomicInteger()
        val drainTimedOut = AtomicBoolean(false)
        val job = launch {
            try {
                ColorVideoExporter.executeCancellableNativeSession<String>(
                    startSession = { onComplete -> completion = onComplete; 29L },
                    cancelSession = { id ->
                        assertEquals(29L, id)
                        cancelCalls.incrementAndGet()
                        completion?.invoke("stopped", null)
                    },
                    onNativeFinished = lease::markNativeFinished,
                    drainTimeoutMillis = 1_000L,
                    onDrainTimeout = { drainTimedOut.set(true) }
                )
            } finally {
                lease.requestCleanup()
            }
        }
        try {
            yield()
            job.cancelAndJoin()
            assertEquals(1, cancelCalls.get())
            assertFalse("A delivered callback must avoid the timeout", drainTimedOut.get())
            assertFalse("Inputs should be removed after native completion", stagedInput.exists())
        } finally {
            lease.markNativeFinished()
            lease.requestCleanup()
            stagedInput.delete()
        }
    }

    @Test fun missingTransferMetadataIsTreatedAsSdrNotBlocked() {
        // Prince 19 Dec: phone video without color_transfer -> black preview + red error.
        val unknown = ColorVideoExporter.classifySource(1920, 1080, 10.0, "yuv420p", "unknown")
        assertTrue(unknown.supported); assertTrue(unknown.assumedSdr); assertNotNull(unknown.warning)
        val missing = ColorVideoExporter.classifySource(1280, 720, 5.0, "nv12", "")
        assertTrue(missing.supported); assertTrue(missing.assumedSdr)
        val tenBit = ColorVideoExporter.classifySource(1920, 1080, 8.0, "yuv420p10le", "unspecified")
        assertTrue(tenBit.supported); assertTrue(tenBit.assumedSdr)
    }

    @Test fun knownSdrAndBt2020GammaAreSupportedWithoutAssumption() {
        val bt709 = ColorVideoExporter.classifySource(1920, 1080, 8.0, "yuv420p", "bt709")
        assertTrue(bt709.supported); assertFalse(bt709.assumedSdr); assertNull(bt709.warning)
        val bt2020 = ColorVideoExporter.classifySource(1920, 1080, 8.0, "yuv420p10le", "bt2020-10")
        assertTrue(bt2020.supported); assertFalse(bt2020.assumedSdr)
    }

    @Test fun trueHdrAndWeirdFormatsStayBlocked() {
        assertFalse(ColorVideoExporter.classifySource(1920, 1080, 8.0, "yuv420p10le", "smpte2084").supported)
        assertFalse(ColorVideoExporter.classifySource(1920, 1080, 8.0, "yuv420p10le", "arib-std-b67").supported)
        assertFalse(ColorVideoExporter.classifySource(1920, 1080, 8.0, "yuv410p", "").supported)
        assertFalse(ColorVideoExporter.classifySource(0, 1080, 8.0, "yuv420p", "").supported)
        assertFalse(ColorVideoExporter.classifySource(1920, 1080, 0.0, "yuv420p", "").supported)
        assertFalse(ColorVideoExporter.classifySource(5000, 1080, 8.0, "yuv420p", "").supported)
    }

    @Test fun hdrSmoothColorGradeRecipeResetAndStrengthOf() {
        val full = hdrSmoothColorGrade(ColorStudioGrade(), 1f)
        assertEquals(0.55f, full.hdr, 0.001f)
        assertEquals(1.08f, full.contrast, 0.001f)
        assertEquals(1.18f, full.saturation, 0.001f)
        assertEquals(0.20f, full.sharpness, 0.001f)
        assertEquals(5, full.lumaCurve.size)
        assertEquals(0f, full.lumaCurve.first(), 0.001f)
        assertEquals(1f, full.lumaCurve.last(), 0.001f)
        for (i in 1 until full.lumaCurve.size) assertTrue(full.lumaCurve[i] >= full.lumaCurve[i - 1])
        val reset = hdrSmoothColorGrade(full, 0f)
        assertEquals(0f, reset.hdr, 0.001f)
        assertEquals(1f, reset.contrast, 0.001f)
        assertEquals(ColorStudioGrade().lumaCurve, reset.lumaCurve)
        assertEquals(0.7f, hdrSmoothColorStrengthOf(hdrSmoothColorGrade(ColorStudioGrade(), 0.7f))!!, 0.01f)
        assertNull(hdrSmoothColorStrengthOf(ColorStudioGrade(contrast = 1.3f)))
        assertNull(hdrSmoothColorStrengthOf(ColorStudioGrade()))
        // Unrelated fields preserved; strength clamped.
        val preserved = hdrSmoothColorGrade(ColorStudioGrade(brightness = 0.2f), 2f)
        assertEquals(0.2f, preserved.brightness, 0.001f)
        assertEquals(0.55f, preserved.hdr, 0.001f)
    }

    @Test fun hdrSmoothColorGradeStrengthScalesAndZeroWritesNoEffect() {
        val neutral = ColorStudioGrade()
        val none = hdrSmoothColorGrade(neutral, 0f)
        assertEquals(neutral, none)
        val half = hdrSmoothColorGrade(neutral, 0.5f)
        assertEquals(0.275f, half.hdr, 0.001f)
        assertEquals(1.04f, half.contrast, 0.001f)
        assertEquals(1.09f, half.saturation, 0.001f)
        assertEquals(0.10f, half.sharpness, 0.001f)
        assertTrue(half.lumaCurve[1] > neutral.lumaCurve[1])
        assertTrue(half.lumaCurve[3] < neutral.lumaCurve[3])
        // Strength 0 has no HDR effect: the preview LUT renders the same
        // pixels as the neutral grade; half strength changes them.
        val sample = 0xFFB45A28.toInt()
        val plain = ColorStudioLut(neutral).processColor(sample)
        assertEquals(plain, ColorStudioLut(none).processColor(sample))
        assertTrue(ColorStudioLut(half).processColor(sample) != plain)
        // Preview LUT and export LUT texture share the same grade lattice.
        val size = 5
        val texture = half.toLutTexture(size)
        val previewLut = ColorStudioLut(half, size)
        for (r in 0 until size) for (g in 0 until size) for (b in 0 until size) {
            val input = 0xFF000000.toInt() or
                (((r * 255 + (size - 1) / 2) / (size - 1)) shl 16) or
                (((g * 255 + (size - 1) / 2) / (size - 1)) shl 8) or
                ((b * 255 + (size - 1) / 2) / (size - 1))
            assertEquals(
                previewLut.processColor(input),
                texture.pixels[r * size * size + b * size + g]
            )
        }
    }

    @Test fun hdrSmoothColorGradeKeepsManualLightAndColorLive() {
        val manual = ColorStudioGrade(
            brightness = 0.25f,
            contrast = 1.2f,
            saturation = 1.1f,
            shadows = ColorWheelVector(0.3f, -0.2f),
            rCurve = listOf(0f, 0.2f, 0.45f, 0.8f, 1f),
            lumaCurve = listOf(0f, 0.22f, 0.52f, 0.78f, 1f),
            hdr = 0.2f,
            sharpness = 0.15f
        )
        val half = hdrSmoothColorGrade(manual, 0.5f)
        assertEquals(0.25f, half.brightness, 0.001f)
        assertEquals(manual.shadows, half.shadows)
        assertEquals(manual.rCurve, half.rCurve)
        // Strength is derived while manual brightness, wheels and RGB curves are set.
        assertEquals(0.5f, hdrSmoothColorStrengthOf(half)!!, 0.001f)
        // Manual Light & Color edits turn the look OFF instead of snapping back.
        assertNull(hdrSmoothColorStrengthOf(half.copy(contrast = 1.3f)))
        assertNull(hdrSmoothColorStrengthOf(half.copy(saturation = 1.05f)))
        // Toggle OFF keeps manual brightness, wheels, RGB curves and the
        // manual recipes captured before the look was turned ON.
        val off = hdrSmoothColorReset(half, HdrSmoothColorManual.from(manual))
        assertEquals(0.2f, off.hdr, 0.001f)
        assertEquals(1.2f, off.contrast, 0.001f)
        assertEquals(1.1f, off.saturation, 0.001f)
        assertEquals(0.15f, off.sharpness, 0.001f)
        assertEquals(manual.lumaCurve, off.lumaCurve)
        assertEquals(0.25f, off.brightness, 0.001f)
        assertEquals(manual.shadows, off.shadows)
        assertEquals(manual.rCurve, off.rCurve)
        assertNull(hdrSmoothColorStrengthOf(off))
        // ON writes the recipe contrast/saturation; OFF restores manual values.
        assertEquals(1.04f, half.contrast, 0.001f)
        assertEquals(1.09f, half.saturation, 0.001f)
    }

    @Test fun hdrSmoothColorResetKeepsManualContrastAndSaturation() {
        val luma = listOf(0f, 0.22f, 0.52f, 0.78f, 1f)
        val manual = ColorStudioGrade(contrast = 1.35f, saturation = 0.75f, hdr = 0.2f, sharpness = 0.15f, lumaCurve = luma)
        val on = hdrSmoothColorGrade(manual, 0.5f)
        assertEquals(1.04f, on.contrast, 0.001f)
        assertEquals(1.09f, on.saturation, 0.001f)
        val off = hdrSmoothColorReset(on, HdrSmoothColorManual.from(manual))
        assertEquals(1.35f, off.contrast, 0.001f)
        assertEquals(0.75f, off.saturation, 0.001f)
        assertEquals(0.2f, off.hdr, 0.001f)
        assertEquals(0.15f, off.sharpness, 0.001f)
        assertEquals(luma, off.lumaCurve)
        assertNull(hdrSmoothColorStrengthOf(off))
    }

    @Test fun hdrSmoothColorOnToOffPreservesManualHdrSharpnessAndLuma() {
        val luma = listOf(0f, 0.22f, 0.52f, 0.78f, 1f)
        val manual = HdrSmoothColorManual(1.2f, 1.1f, 0.2f, 0.15f, luma)
        val base = ColorStudioGrade(contrast = 1.2f, saturation = 1.1f, hdr = 0.2f, sharpness = 0.15f, lumaCurve = luma)
        val on = hdrSmoothColorGrade(base, 0.5f)
        assertTrue(hdrSmoothColorStrengthOf(on) != null)
        val off = hdrSmoothColorReset(on, manual)
        assertEquals(0.2f, off.hdr, 0.001f)
        assertEquals(0.15f, off.sharpness, 0.001f)
        assertEquals(luma, off.lumaCurve)
        assertNull(hdrSmoothColorStrengthOf(off))
    }

    @Test fun hdrSmoothColorOffViaRecipeEditKeepsManualBaseline() {
        val luma = listOf(0f, 0.22f, 0.52f, 0.78f, 1f)
        val manual = HdrSmoothColorManual(1.35f, 0.75f, 0.2f, 0.15f, luma)
        val base = ColorStudioGrade(contrast = 1.35f, saturation = 0.75f, hdr = 0.2f, sharpness = 0.15f, lumaCurve = luma)
        val on = hdrSmoothColorGrade(base, 0.5f)
        assertTrue(hdrSmoothColorStrengthOf(on) != null)
        val edited = on.copy(contrast = 1.3f)
        assertNull(hdrSmoothColorStrengthOf(edited))
        // ON->OFF transition must not store recipe values as manual.
        val kept = hdrSmoothColorManualBaseline(manual, on, isOn = false, wasOn = true, grade = edited)
        assertEquals(manual, kept)
        // Explicit manual edit while OFF updates only the edited field.
        val editedOff = edited.copy(contrast = 1.4f)
        val refreshed = hdrSmoothColorManualBaseline(kept, edited, isOn = false, wasOn = false, grade = editedOff)
        assertEquals(1.4f, refreshed.contrast, 0.001f)
        assertEquals(manual.saturation, refreshed.saturation, 0.001f)
        assertEquals(manual.hdr, refreshed.hdr, 0.001f)
        assertEquals(manual.sharpness, refreshed.sharpness, 0.001f)
        assertEquals(manual.lumaCurve, refreshed.lumaCurve)
    }

    @Test fun hdrSmoothColorSliderToZeroRestoresManualBaseline() {
        val luma = listOf(0f, 0.22f, 0.52f, 0.78f, 1f)
        val manual = HdrSmoothColorManual(1.35f, 0.75f, 0.2f, 0.15f, luma)
        val base = ColorStudioGrade(contrast = 1.35f, saturation = 0.75f, hdr = 0.2f, sharpness = 0.15f, lumaCurve = luma)
        val on = hdrSmoothColorGrade(base, 0.5f)
        assertTrue(hdrSmoothColorStrengthOf(on) != null)
        val off = hdrSmoothColorReset(on, manual)
        assertEquals(1.35f, off.contrast, 0.001f)
        assertEquals(0.75f, off.saturation, 0.001f)
        assertEquals(0.2f, off.hdr, 0.001f)
        assertEquals(0.15f, off.sharpness, 0.001f)
        assertEquals(luma, off.lumaCurve)
        assertNull(hdrSmoothColorStrengthOf(off))
        // Slider-to-zero OFF transition must not refresh the baseline.
        assertEquals(manual, hdrSmoothColorManualBaseline(manual, on, isOn = false, wasOn = true, grade = off))
    }

    @Test fun colourMatchStrengthVerifiesBrightnessDeltaWithinTolerance() {
        val neutral = ColorStudioGrade()
        val half = colourMatchGrade(neutral, 0.5f)
        assertEquals(0.04f, half.brightness, 0.001f)
        assertEquals(1.03f, half.contrast, 0.001f)
        assertEquals(1.06f, half.saturation, 0.001f)
        assertEquals(0.5f, colourMatchStrengthOf(half, 0f)!!, 0.001f)
        // Strength 0 keeps the grade unchanged and is not detected as ON.
        assertEquals(neutral, colourMatchGrade(neutral, 0f))
        assertNull(colourMatchStrengthOf(colourMatchGrade(neutral, 0f), 0f))
        assertNull(colourMatchStrengthOf(neutral, 0f))
        // Invalid base is rejected instead of silently matching.
        assertNull(colourMatchStrengthOf(half, Float.NaN))
        // A manual brightness edit invalidates the recipe (toggle must not stay ON).
        assertNull(colourMatchStrengthOf(half.copy(brightness = 0.5f), 0f))
        assertNull(colourMatchStrengthOf(half.copy(brightness = half.brightness + 0.03f), 0f))
        // Within tolerance of the recipe delta is still ON.
        assertEquals(0.5f, colourMatchStrengthOf(half.copy(brightness = 0.05f), 0f)!!, 0.001f)
        // Manual contrast edit also invalidates the recipe.
        assertNull(colourMatchStrengthOf(half.copy(contrast = 1.2f), 0f))
        // Manual brightness set before the match is kept; the delta check uses it.
        val based = colourMatchGrade(ColorStudioGrade(brightness = 0.2f), 0.75f)
        assertEquals(0.26f, based.brightness, 0.001f)
        assertEquals(0.75f, colourMatchStrengthOf(based, 0.2f)!!, 0.001f)
        // A non-zero manual brightness must not read OFF when the base is passed.
        assertNull(colourMatchStrengthOf(based, 0f))
        assertNull(colourMatchStrengthOf(based.copy(brightness = 0.2f), 0.2f))
        // Brightness clamp at the top of the range still matches the recipe.
        val clamped = colourMatchGrade(ColorStudioGrade(brightness = 0.98f), 1f)
        assertEquals(1f, clamped.brightness, 0.001f)
        assertEquals(1f, colourMatchStrengthOf(clamped, 0.98f)!!, 0.001f)
    }

    @Test fun publishesCompletedColorOutputWithTheExistingFinalNamePrefix() {
        val directory = Files.createTempDirectory("color-publish-test").toFile()
        try {
            val pending = File.createTempFile("color_pending_", ".mp4", directory)
            val content = byteArrayOf(1, 2, 3, 4)
            pending.writeBytes(content)

            val published = ColorVideoExporter.publishPendingOutput(pending)

            assertTrue(published.isFile)
            assertEquals(directory, published.parentFile)
            assertTrue(published.name.startsWith("color_"))
            assertFalse(published.name.startsWith("color_pending_"))
            assertArrayEquals(content, published.readBytes())
            assertFalse(pending.exists())
        } finally {
            directory.deleteRecursively()
        }
    }
}
