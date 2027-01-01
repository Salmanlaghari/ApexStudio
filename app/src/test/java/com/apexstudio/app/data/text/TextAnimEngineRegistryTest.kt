package com.apexstudio.app.data.text

import com.apexstudio.app.domain.model.TextOverlay
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests for the text animation preset engine registry. */
class TextAnimEngineRegistryTest {

    private fun overlay(text: String = "Hello Brave World"): TextOverlay =
        TextOverlay(id = "t", text = text, startMs = 0L, endMs = 5_000L, animationType = "NONE")

    private fun nonzeroDelta(a: TextAnimEngine.State, b: TextAnimEngine.State): Boolean =
        a.alpha != b.alpha ||
            a.scaleX != b.scaleX || a.scaleY != b.scaleY ||
            a.transXFrac != b.transXFrac || a.transYFrac != b.transYFrac ||
            a.rotXDeg != b.rotXDeg || a.rotYDeg != b.rotYDeg || a.rotZDeg != b.rotZDeg ||
            a.blurFrac != b.blurFrac || (a.charsToShow ?: -1) != (b.charsToShow ?: -1)

    private fun nonzeroDelta(a: TextFrameState, b: TextFrameState): Boolean =
        a.alpha != b.alpha ||
            a.scaleX != b.scaleX || a.scaleY != b.scaleY ||
            a.dxFrac != b.dxFrac || a.dyFrac != b.dyFrac ||
            a.rotationDeg != b.rotationDeg ||
            a.blurFrac != b.blurFrac

    // ------------------------------------------------------------------
    // Preset integrity: every registered preset really animates.
    // ------------------------------------------------------------------

    @Test
    fun `every preset has a real non-static renderer and unique id`() {
        val presets = TextAnimPresetRegistry.presets
        assertTrue(presets.isNotEmpty())
        // unique ids
        val ids = presets.map { it.id }
        assertEquals(ids.size, ids.toSet().size)

        presets.forEach { preset ->
            val engineId = TextAnimPresetRegistry.engineIdOf(preset)
            // It must map to an id the engine actually implements (not a typo).
            assertTrue(
                "preset ${preset.id} has no implemented engine motion: $engineId",
                TextAnimEngine.isKnownEngineId(engineId) ||
                    TextAnimEngine.normalizeIntro(engineId) != "NONE" ||
                    TextAnimEngine.normalizeOutro(engineId) != "NONE"
            )
            // At least one of intro/outro is a real animation (no fully static preset).
            val intro = TextAnimEngine.normalizeIntro(preset.intro)
            val outro = TextAnimEngine.normalizeOutro(preset.outro)
            assertTrue(
                "preset ${preset.id} is fully static (intro=$intro outro=$outro)",
                intro != "NONE" || outro != "NONE"
            )
            // Phases are sane.
            val phase = TextAnimPresetRegistry.phaseOf(preset)
            assertTrue(
                "preset ${preset.id} has a valid phase, got $phase",
                phase != TextAnimPresetRegistry.Phase.INTRO || intro != "NONE"
            )
        }
    }

    @Test
    fun `every preset produces real per-frame motion across its timeline`() {
        val base = overlay()
        TextAnimPresetRegistry.presets.forEach { preset ->
            val params = TextAnimPresetRegistry.Params(durationMs = 800L, intensity = 1f)
            val times = listOf(0L, 100L, 250L, 400L, 600L, 800L, 1_200L, 2_000L, 3_500L)
            val changed = times.zipWithNext().any { (start, end) ->
                nonzeroDelta(
                    TextAnimPresetRegistry.render(preset, params, base, start),
                    TextAnimPresetRegistry.render(preset, params, base, end)
                )
            }
            assertTrue(
                "preset ${preset.id} does not animate at any sampled time",
                changed
            )
        }
    }

    @Test
    fun `all categories in catalogue are covered by the registry`() {
        assertEquals(
            TextAnimationCatalogue.categories,
            TextAnimPresetRegistry.categories()
        )
    }

    @Test
    fun `search and category filters work from the single source of truth`() {
        val byFade = TextAnimPresetRegistry.byCategory(
            TextAnimPresetRegistry.categories().first { it.contains("Fade", ignoreCase = true) }
        )
        assertTrue(byFade.all { it.category.equals(TextAnimPresetRegistry.byCategory(
            TextAnimPresetRegistry.categories().first { it.contains("Fade", ignoreCase = true) }
        )[0].category, ignoreCase = true) })
        assertTrue(TextAnimPresetRegistry.search("fade").isNotEmpty())
        assertTrue(TextAnimPresetRegistry.search("nonexistent-xyz").isEmpty())
        assertNotNull(TextAnimPresetRegistry.find(TextAnimPresetRegistry.presets.first().id))
    }

    // ------------------------------------------------------------------
    // Parameter clamping
    // ------------------------------------------------------------------

    @Test
    fun `duration is clamped to the supported range`() {
        val p = TextAnimPresetRegistry.Params(durationMs = 1L)
        assertEquals(MIN_DURATION_MS, p.clamped().durationMs)
        val p2 = TextAnimPresetRegistry.Params(durationMs = 999_999L)
        assertEquals(MAX_DURATION_MS, p2.clamped().durationMs)
        val p3 = TextAnimPresetRegistry.Params(durationMs = 500L)
        assertEquals(500L, p3.clamped().durationMs)
    }

    @Test
    fun `intensity is clamped to 0 to 1 and zero is static`() {
        val low = TextAnimPresetRegistry.Params(intensity = -5f).clamped()
        assertEquals(0f, low.intensity, 0.001f)
        val high = TextAnimPresetRegistry.Params(intensity = 10f).clamped()
        assertEquals(1f, high.intensity, 0.001f)

        val preset = TextAnimPresetRegistry.presets.first { TextAnimEngine.normalizeIntro(it.intro) == "ZOOM_IN" }
        val base = overlay()
        val staticState = TextAnimPresetRegistry.render(
            preset, TextAnimPresetRegistry.Params(intensity = 0f), base, 400L
        )
        val fullState = TextAnimPresetRegistry.render(
            preset, TextAnimPresetRegistry.Params(intensity = 1f), base, 400L
        )
        // At intensity 0 the scale delta from 1.0 collapses to 0, i.e. static
        // in transform; alpha is the smooth-add fade over 250ms and may be
        // <1 only early, but at 400ms it should be full. Check no motion.
        assertEquals(1f, staticState.scaleX, 0.001f)
        assertEquals(1f, staticState.scaleY, 0.001f)
        // Full intensity produces a zoomed-in scale at t=0 (pre-fade).
        assertTrue(fullState.scaleX != 1f || fullState.transXFrac != 0f || fullState.transYFrac != 0f || fullState.rotZDeg != 0f || fullState.blurFrac != 0f)
    }

    @Test
    fun `direction flips horizontal or vertical travel`() {
        val preset = TextAnimPresetRegistry.presets.first {
            TextAnimEngine.normalizeIntro(it.intro) == "SLIDE_UP"
        }
        val base = overlay()
        val up = TextAnimPresetRegistry.render(
            preset, TextAnimPresetRegistry.Params(direction = null, intensity = 1f), base, 400L
        )
        val down = TextAnimPresetRegistry.render(
            preset, TextAnimPresetRegistry.Params(direction = "DOWN", intensity = 1f), base, 400L
        )
        assertTrue("UP/DOWN should flip vertical travel", up.transYFrac != down.transYFrac)

        listOf("SLIDE_LEFT", "SLIDE_RIGHT").forEach { engineId ->
            val preset = TextAnimPresetRegistry.presets.first {
                TextAnimEngine.normalizeIntro(it.intro) == engineId
            }
            val natural = TextAnimPresetRegistry.render(
                preset, TextAnimPresetRegistry.Params(direction = null, intensity = 1f), base, 400L
            )
            val left = TextAnimPresetRegistry.render(
                preset, TextAnimPresetRegistry.Params(direction = "LEFT", intensity = 1f), base, 400L
            )
            val right = TextAnimPresetRegistry.render(
                preset, TextAnimPresetRegistry.Params(direction = "RIGHT", intensity = 1f), base, 400L
            )
            if (engineId == "SLIDE_LEFT") {
                assertEquals("LEFT preserves SLIDE_LEFT's natural travel", natural.transXFrac, left.transXFrac, 0.0001f)
            }
            assertTrue("LEFT must match documented leftward travel for $engineId", left.transXFrac > 0f)
            assertTrue("RIGHT must match documented rightward travel for $engineId", right.transXFrac < 0f)
            assertTrue("LEFT/RIGHT should override $engineId horizontal travel", left.transXFrac * right.transXFrac < 0f)
        }
    }

    @Test
    fun `horizontal outro direction is resolved from its own phase`() {
        val base = overlay().copy(
            animationType = "3D_FLIP_X",
            animationDurationMs = 800L,
            animationIntensity = 1f,
            outroAnimationType = "SLIDE_LEFT_OUT",
            outroAnimationDurationMs = 800L,
            staggerMode = "WHOLE"
        )
        val left = TextAnimEngine.compute(base.copy(animationDirection = "LEFT"), 4_600L)
        val right = TextAnimEngine.compute(base.copy(animationDirection = "RIGHT"), 4_600L)
        assertTrue("LEFT outro exits left", left.transXFrac < 0f)
        assertTrue("RIGHT outro exits right", right.transXFrac > 0f)
    }

    // ------------------------------------------------------------------
    // Preview = export parity at model level
    // ------------------------------------------------------------------

    @Test
    fun `preview and export produce identical model state for every preset`() {
        val base = overlay()
        TextAnimPresetRegistry.presets.forEach { preset ->
            val params = TextAnimPresetRegistry.Params(durationMs = 1_200L, intensity = 0.75f, direction = "UP")
            val introEngineId = TextAnimEngine.normalizeIntro(preset.intro)
            val outroEngineId = TextAnimEngine.normalizeOutro(preset.outro)
            val has3dExportAnalogue = introEngineId in setOf(
                "3D_FLIP_X", "3D_ROTATE_Y", "3D_DEPTH_WARP", "3D_SWING", "3D_TUMBLE", "3D_ISOMETRIC"
            )
            val has3dOutro = outroEngineId in setOf(
                "3D_FLIP_X", "3D_ROTATE_Y", "3D_DEPTH_WARP", "3D_SWING", "3D_TUMBLE", "3D_ISOMETRIC"
            )
            var analogueTransformsDiffer = false
            for (t in listOf(0L, 300L, 900L, 1_800L, 3_000L)) {
                val preview = TextAnimPresetRegistry.render(preset, params, base, t, forExport = false)
                val export = TextAnimPresetRegistry.render(preset, params, base, t, forExport = true)
                assertEquals(
                    "preview/export mismatch for ${preset.id} at $t",
                    preview.alpha, export.alpha, 0.0001f
                )
                if (has3dExportAnalogue) {
                    analogueTransformsDiffer = analogueTransformsDiffer ||
                        preview.scaleX != export.scaleX || preview.scaleY != export.scaleY ||
                        preview.transXFrac != export.transXFrac || preview.transYFrac != export.transYFrac ||
                        preview.rotXDeg != export.rotXDeg || preview.rotYDeg != export.rotYDeg ||
                        preview.rotZDeg != export.rotZDeg
                } else {
                    assertEquals(preview.scaleX, export.scaleX, 0.0001f)
                    assertEquals(preview.scaleY, export.scaleY, 0.0001f)
                    assertEquals(preview.transXFrac, export.transXFrac, 0.0001f)
                    assertEquals(preview.transYFrac, export.transYFrac, 0.0001f)
                    assertEquals(preview.rotZDeg, export.rotZDeg, 0.0001f)
                }
            }
            if (has3dExportAnalogue) {
                assertTrue("3D intro export analogue should intentionally use different transforms for $introEngineId", analogueTransformsDiffer)
            } else {
                // Export's 2D analogue is implemented in computeIntro; an
                // outro-only 3D id with a 2D intro is not exempted from parity.
                assertFalse("outro-only 3D id must not inherit the intro-only export exception: $outroEngineId", analogueTransformsDiffer)
            }
            if (has3dOutro && !has3dExportAnalogue) {
                assertFalse("3D outro with a 2D intro stays on the shared outro path", analogueTransformsDiffer)
            }
        }
    }

    @Test
    fun `export 3D analogues match exact expected values at half intro progress`() {
        val expected = mapOf(
            "3D_FLIP_X" to listOf(0.5f, 0.85f, 0.70710677f, 0f),
            "3D_ROTATE_Y" to listOf(0.5f, 0.70710677f, 0.85f, 0f),
            "3D_DEPTH_WARP" to listOf(0.5f, 0.3625f, 0.3625f, 0f),
            "3D_SWING" to listOf(1f, 1f, 1f, -5.3033f),
            "3D_TUMBLE" to listOf(0.5f, 0.7f, 0.7f, 60f),
            "3D_ISOMETRIC" to listOf(0.5f, 0.85f, 0.85f, -8f)
        )
        expected.forEach { (engineId, values) ->
            val state = TextAnimEngine.compute(
                overlay().copy(
                    animationType = engineId,
                    animationDurationMs = 800L,
                    animationIntensity = 1f,
                    staggerMode = "WHOLE"
                ),
                timeMs = 400L,
                forExport = true
            )
            assertEquals("$engineId alpha", values[0], state.alpha, 0.0002f)
            assertEquals("$engineId scaleX", values[1], state.scaleX, 0.0002f)
            assertEquals("$engineId scaleY", values[2], state.scaleY, 0.0002f)
            assertEquals("$engineId rotZ", values[3], state.rotZDeg, 0.002f)
        }
    }

    @Test
    fun `3D preset preview and export match inside its distinct outro window`() {
        val preset = TextAnimPresetRegistry.presets.first { it.id == "ae-3d-flip-letters" }
        val base = overlay().copy(
            startMs = 0L,
            endMs = 5_000L,
            animationWindowStartMs = 0L,
            animationWindowEndMs = 5_000L
        )
        val params = TextAnimPresetRegistry.Params(durationMs = 800L, intensity = 1f, direction = "LEFT")
        val timeMs = 4_600L // midpoint of this preset's 800ms SLIDE_LEFT_OUT window
        val preview = TextAnimPresetRegistry.render(preset, params, base, timeMs, forExport = false)
        val export = TextAnimPresetRegistry.render(preset, params, base, timeMs, forExport = true)

        assertTrue("the 3D preset's distinct horizontal outro is active", preview.alpha in 0f..1f && preview.transXFrac < 0f)
        assertEquals("outro preview/export alpha", preview.alpha, export.alpha, 0.0001f)
        assertEquals("outro preview/export translation", preview.transXFrac, export.transXFrac, 0.0001f)
        assertEquals("outro preview/export scale", preview.scaleX, export.scaleX, 0.0001f)
        assertEquals("outro preview/export rotation", preview.rotZDeg, export.rotZDeg, 0.0001f)
    }

    @Test
    fun `2D intro with a 3D outro id does not inherit the intro export exception`() {
        val preset = TextAnimPreset(
            id = "test-2d-intro-3d-outro",
            name = "Test mixed phase",
            category = "Test",
            intro = "FADE_IN",
            introMs = 800L,
            outro = "3D_FLIP_X",
            outroMs = 800L,
            stagger = StaggerMode.WHOLE,
            staggerAmount = 0f,
            tags = emptyList(),
            plainHint = ""
        )
        val base = overlay().copy(
            startMs = 0L,
            endMs = 5_000L,
            animationWindowStartMs = 0L,
            animationWindowEndMs = 5_000L
        )
        val timeMs = 4_600L
        assertEquals("the intro engine is the only export-analogue classifier", "FADE_IN", TextAnimPresetRegistry.engineIdOf(preset))
        val preview = TextAnimPresetRegistry.render(preset, TextAnimPresetRegistry.Params(), base, timeMs)
        val export = TextAnimPresetRegistry.render(preset, TextAnimPresetRegistry.Params(), base, timeMs, forExport = true)

        assertEquals(preview.alpha, export.alpha, 0.0001f)
        assertEquals(preview.scaleX, export.scaleX, 0.0001f)
        assertEquals(preview.scaleY, export.scaleY, 0.0001f)
        assertEquals(preview.transXFrac, export.transXFrac, 0.0001f)
        assertEquals(preview.transYFrac, export.transYFrac, 0.0001f)
        assertEquals(preview.rotXDeg, export.rotXDeg, 0.0001f)
        assertEquals(preview.rotYDeg, export.rotYDeg, 0.0001f)
        assertEquals(preview.rotZDeg, export.rotZDeg, 0.0001f)
    }

    @Test
    fun `engine sample equals registry render for the same params`() {
        // Pick a real kinetic, INTRO_OUTRO preset by id (no `|| true` fallback):
        // POP_SPRING intro + FADE_OUT outro, so the outro must NOT reuse the
        // intro engine id (see render()).
        val preset = TextAnimPresetRegistry.presets.first {
            it.id == "ae-kinetic-pop-burst"
        }
        val params = TextAnimPresetRegistry.Params(durationMs = 700L, intensity = 0.6f, direction = "RIGHT")
        val base = overlay()
        // Sample INSIDE the outro window so the outro actually runs: the
        // cycle is intro + hold + outro + gap; pick a time after the intro
        // span and before the cycle ends.
        val cycle = TextAnimationAssist.cycleMs(
            TextAnimationAssist.Candidate(
                introType = preset.intro,
                outroType = preset.outro,
                introDurationMs = params.durationMs,
                outroDurationMs = params.durationMs,
                staggerMode = preset.stagger.name,
                staggerAmount = params.intensity
            ).clamped()
        )
        val introSpan = if (TextAnimEngine.normalizeIntro(preset.intro) == "NONE") 0L else params.durationMs
        val t = introSpan + (cycle / 3L)  // inside the outro/hold region
        assertTrue("sample time $t should be inside cycle $cycle", t in 0 until cycle)
        val viaRegistry = TextAnimPresetRegistry.render(preset, params, base, t)
        val viaEngine = TextAnimEngine.compute(
            base.copy(
                animationType = preset.intro,
                animationDurationMs = params.durationMs,
                animationIntensity = params.intensity,
                animationDirection = params.direction,
                outroAnimationType = preset.outro,
                outroAnimationDurationMs = params.durationMs,
                staggerMode = "WHOLE",
                staggerAmount = params.intensity
            ),
            t
        )
        assertEquals(viaEngine.alpha, viaRegistry.alpha, 0.0001f)
        assertEquals(viaEngine.scaleX, viaRegistry.scaleX, 0.0001f)
        assertEquals(viaEngine.transYFrac, viaRegistry.transYFrac, 0.0001f)
    }

    @Test
    fun `intro_outro preset does not replay the intro as its outro`() {
        val preset = TextAnimPresetRegistry.presets.first { it.id == "ae-kinetic-pop-burst" }
        // The outro engine id must be the preset's OWN outro (FADE_OUT),
        // not the intro engine id (POP_SPRING) — otherwise INTRO_OUTRO
        // plays the entrance twice.
        val outroId = TextAnimPresetRegistry.engineIdOf(preset)
        val introNorm = TextAnimEngine.normalizeIntro(preset.intro)
        val outroNorm = TextAnimEngine.normalizeOutro(preset.outro)
        assertNotEquals(
            "outro must not reuse the intro engine id",
            introNorm,
            outroNorm
        )
        // And the registry render must use the distinct outro id.
        val params = TextAnimPresetRegistry.Params(durationMs = 600L, intensity = 1f)
        val base = overlay()
        val cycle = TextAnimationAssist.cycleMs(
            TextAnimationAssist.Candidate(
                introType = preset.intro,
                outroType = preset.outro,
                introDurationMs = params.durationMs,
                outroDurationMs = params.durationMs,
                staggerMode = preset.stagger.name,
                staggerAmount = params.intensity
            ).clamped()
        )
        val t = params.durationMs + cycle / 3L  // well past the intro
        val state = TextAnimPresetRegistry.render(preset, params, base, t)
        // FADE_OUT settles alpha toward 0; a wrongly-replayed POP_SPRING
        // outro would still be mid-scale. Compare against an explicit
        // engine compute with the real outro id.
        val expected = TextAnimEngine.compute(
            base.copy(
                animationType = preset.intro,
                animationDurationMs = params.durationMs,
                animationIntensity = params.intensity,
                animationDirection = params.direction,
                outroAnimationType = preset.outro,  // real outro, not the intro id
                outroAnimationDurationMs = params.durationMs,
                staggerMode = "WHOLE",
                staggerAmount = params.intensity
            ),
            t
        )
        assertEquals(expected.alpha, state.alpha, 0.0001f)
        assertEquals(expected.scaleX, state.scaleX, 0.0001f)
    }

    // ------------------------------------------------------------------
    // Backward compatibility: old animation ids map to current engine ids
    // ------------------------------------------------------------------

    @Test
    fun `legacy animation ids map to current engine ids`() {
        val map = TextAnimPresetRegistry::legacyMap
        assertEquals("FADE_IN", map("fade_in"))
        assertEquals("SLIDE_UP", map("fade_up"))
        assertEquals("POP_SPRING", map("pop_bounce"))
        assertEquals("POP_SPRING", map("scale_pop"))
        assertEquals("BOUNCE", map("bounce_in"))
        assertEquals("GLITCH_IN", map("shake_text"))
        assertEquals("3D_FLIP_X", map("3d_flip"))
        assertEquals("FADE_IN", map("FADE_IN")) // already canonical
    }

    @Test
    fun `old project animation ids still render with motion`() {
        val legacyText = "Old project text"
        val old = TextOverlay(
            id = "old",
            text = legacyText,
            startMs = 0L,
            endMs = 5_000L,
            animationType = "pop_bounce",
            animationDurationMs = 800L
        )
        val legacyState = TextAnimationEngine.resolve(old, 400L)
        val oldTimes = listOf(0L, 200L, 400L, 700L)
        var changed = false
        for (t in oldTimes) {
            val a = TextAnimationEngine.resolve(old, t)
            val b = TextAnimationEngine.resolve(old, t + 1L)
            if (nonzeroDelta(a, b)) changed = true
        }
        assertTrue("legacy pop_bounce text does not animate", changed)

        // The engine resolves via the same mapper, so a resolved frame matches
        // the canonical equivalent.
        val canonical = old.copy(animationType = "POP_SPRING")
        val at = 400L
        assertEquals(
            TextAnimationEngine.resolve(canonical, at).alpha,
            TextAnimationEngine.resolve(old, at).alpha,
            0.0001f
        )
    }

    @Test
    fun `unknown animation ids pass through and remain non-crashing`() {
        val map = TextAnimPresetRegistry::legacyMap
        // Unknown ids are returned uppercased (pass-through) not silently dropped.
        assertEquals("SOMETHING_NEW", map("something_new"))
        val overlay = TextOverlay(id = "x", text = "x", startMs = 0L, endMs = 1_000L, animationType = "something_new")
        // Resolving must not throw and must be stable (a no-op/identity frame).
        val s = TextAnimationEngine.resolve(overlay, 500L)
        assertTrue(s.alpha in 0f..1f)
    }

    // ------------------------------------------------------------------
    // Serialization compatibility: old JSON without new fields still loads
    // ------------------------------------------------------------------

    @Test
    fun `legacy text overlay JSON without intensity or direction loads with defaults`() {
        val json = Json { ignoreUnknownKeys = true }
        val legacy = """{"id":"t","text":"hi","startMs":0,"endMs":1000,"animationType":"FADE_IN","animationDurationMs":800}"""
        val decoded = json.decodeFromString(TextOverlay.serializer(), legacy)
        assertEquals(1f, decoded.animationIntensity, 0.001f)
        assertEquals(null, decoded.animationDirection)
        // It still renders the intended animation.
        val s = TextAnimationEngine.resolve(decoded, 400L)
        assertTrue(s.alpha in 0f..1f)
    }
}
