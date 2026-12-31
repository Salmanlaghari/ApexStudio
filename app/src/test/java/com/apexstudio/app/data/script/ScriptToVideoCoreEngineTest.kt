package com.apexstudio.app.data.script

import com.apexstudio.app.data.captions.CaptionStyles
import com.apexstudio.app.data.stock.StockItem
import com.apexstudio.app.data.template.ApexTemplateCatalog
import com.apexstudio.app.domain.model.StylisticEffectType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScriptToVideoCoreEngineTest {

    private fun stock(id: String, title: String) = StockItem(
        id = id,
        title = title,
        thumbUrl = "https://example.org/$id.jpg",
        downloadUrl = "https://example.org/$id.webm",
        creator = "Creator $id",
        license = "CC BY 4.0",
        isVideo = true,
        source = "Wikimedia Commons"
    )

    @Test
    fun apexAiConfig_validatesHttpsAndNonPlaceholderKey() {
        assertFalse(ApexAiConfig("", "").isConfigured)
        assertFalse(ApexAiConfig("https://api.example.com/script", "").isConfigured)
        assertFalse(ApexAiConfig("https://api.example.com/script", "YOUR_API_KEY_HERE").isConfigured)
        assertFalse(ApexAiConfig("http://api.example.com/script", "valid-test-key").isConfigured)
        assertTrue(ApexAiConfig("https://api.example.com/script", "valid-test-key").isConfigured)
    }

    @Test
    fun generateScriptForTopic_unconfiguredDoesNotCallClient() = runBlocking {
        var invoked = false
        val fakeClient = object : ApexAiScriptClient {
            override suspend fun generateScript(topic: String, config: ApexAiConfig): AiScriptGenerationResult {
                invoked = true
                return AiScriptGenerationResult(success = true, scriptText = "Should not run")
            }
        }
        val result = ApexAiScriptProvider.generateScriptForTopic(
            topic = "Mountain waterfalls",
            config = ApexAiConfig(endpoint = "", apiKey = ""),
            client = fakeClient
        )
        assertFalse(invoked)
        assertFalse(result.success)
        assertTrue(result.notConfigured)
        assertTrue(result.scriptText.isEmpty())
        assertTrue(result.errorMessage?.contains("API not configured") == true)
    }

    @Test
    fun generateScriptForTopic_configuredDelegatesToClientHonestly() = runBlocking {
        val cfg = ApexAiConfig(endpoint = "https://api.example.com/script", apiKey = "configured-key")
        val okClient = object : ApexAiScriptClient {
            override suspend fun generateScript(topic: String, config: ApexAiConfig): AiScriptGenerationResult {
                return AiScriptGenerationResult(success = true, scriptText = "First line. Second line.")
            }
        }
        val okResult = ApexAiScriptProvider.generateScriptForTopic("Waterfalls", cfg, okClient)
        assertTrue(okResult.success)
        assertEquals("First line. Second line.", okResult.scriptText)

        val errClient = object : ApexAiScriptClient {
            override suspend fun generateScript(topic: String, config: ApexAiConfig): AiScriptGenerationResult {
                return AiScriptGenerationResult(success = false, scriptText = "", errorMessage = "HTTP 503")
            }
        }
        val errResult = ApexAiScriptProvider.generateScriptForTopic("Waterfalls", cfg, errClient)
        assertFalse(errResult.success)
        assertFalse(errResult.notConfigured)
        assertEquals("HTTP 503", errResult.errorMessage)
    }

    @Test
    fun splitScriptAndAutoLooks_assignsRealBundledFiltersAndEffects() {
        val parsed = ScriptToVideoEngine.splitScriptIntoScenes(
            "Waves crash on a sunny beach. Snow covers the tall mountains."
        )
        assertEquals(2, parsed.size)
        val styled = ScriptToVideoEngine.applyAutoLooks(parsed)
        styled.forEach { scene ->
            val filterId = scene.filterPresetId
            if (filterId != null) {
                assertTrue(
                    "Filter $filterId must exist in ApexTemplateCatalog.FILTER_IDS",
                    filterId in ApexTemplateCatalog.FILTER_IDS
                )
            }
        }
        assertNotNull(styled[0].filterPresetId)
        assertNotNull(styled[1].filterPresetId)
        assertEquals(StylisticEffectType.SHARPEN, styled[1].stylisticEffect)
    }

    @Test
    fun moveRemoveAndUpdateSceneHelpers_maintainConsistency() {
        val scenes = ScriptToVideoEngine.splitScriptIntoScenes(
            "Alpha beach sunset. Beta mountain trail. Gamma city lights."
        ).mapIndexed { idx, s ->
            s.copy(
                matchedClip = stock("$idx", "${s.keyword}.webm"),
                downloadedClipPath = "/tmp/$idx.webm",
                voiceoverPath = "/tmp/vo_$idx.wav",
                voiceoverDurationMs = 2_500L
            )
        }

        val moved = ScriptToVideoEngine.moveScene(scenes, 0, 2)
        assertEquals(listOf(0, 1, 2), moved.map { it.index })
        assertEquals(scenes[0].id, moved[2].id)

        val removed = ScriptToVideoEngine.removeScene(scenes, scenes[1].id)
        assertEquals(2, removed.size)
        assertEquals(listOf(0, 1), removed.map { it.index })

        val single = listOf(scenes.first())
        assertEquals(1, ScriptToVideoEngine.removeScene(single, single.first().id).size)

        val filtered = ScriptToVideoEngine.updateSceneFilter(scenes, scenes[0].id, "cinema_teal")
        assertEquals("cinema_teal", filtered[0].filterPresetId)
        assertNull(filtered[1].filterPresetId)

        val effected = ScriptToVideoEngine.updateSceneEffect(scenes, scenes[1].id, StylisticEffectType.SEPIA)
        assertEquals(StylisticEffectType.NONE, effected[0].stylisticEffect)
        assertEquals(StylisticEffectType.SEPIA, effected[1].stylisticEffect)

        val edited = ScriptToVideoEngine.updateSceneText(scenes, scenes[0].id, "New forest waterfall view")
        assertNull(edited[0].voiceoverPath)
        assertEquals(0L, edited[0].voiceoverDurationMs)
        assertNull(edited[0].matchedClip)
        assertEquals("/tmp/vo_1.wav", edited[1].voiceoverPath)
    }

    @Test
    fun buildComposition_attachesGpuFilterAndChosenCaptionStyleWithOverrides() {
        val scenes = listOf(
            ScriptScene(
                id = "s1",
                index = 0,
                text = "Golden sunset over ocean",
                keyword = "beach",
                estimatedDurationMs = 3_500L,
                matchedClip = stock("1", "Sunset.webm"),
                downloadedClipPath = "/tmp/sunset.webm",
                voiceoverPath = "/tmp/vo1.wav",
                voiceoverDurationMs = 4_200L,
                filterPresetId = "sunset_gold",
                stylisticEffect = StylisticEffectType.VIGNETTE
            )
        )
        val style = ScriptSubtitleStyle(
            fontFamily = "serif",
            textColorArgb = 0xFFFFFF00L,
            highlightColorArgb = 0xFF00E5FFL,
            verticalPositionY = 0.25f,
            animationType = "TYPEWRITER",
            captionStyleId = CaptionStyles.WORD_POP_ID,
            customColorsEnabled = true,
            customPositionEnabled = true
        )
        val built = ScriptToVideoEngine.buildComposition(
            scenes = scenes,
            subtitleStyle = style,
            aspectRatio = ScriptAspectRatio.PORTRAIT_9_16,
            resolution = ScriptResolution.HD_1080P
        )
        assertEquals(1, built.clips.size)
        val clip = built.clips.first()
        assertEquals("sunset_gold", clip.gpuFilterConfig.filterPresetId)
        assertEquals(StylisticEffectType.VIGNETTE, clip.gpuFilterConfig.stylisticEffect)
        assertEquals(1, built.audioTracks.size)
        assertTrue(clip.textOverlays.isNotEmpty())
        val overlay = clip.textOverlays.first()
        assertEquals(CaptionStyles.WORD_POP_ID, overlay.captionStyleId)
        assertEquals("serif", overlay.fontFamily)
        assertEquals(0xFFFFFF00L, overlay.colorArgb)
        assertEquals(0xFF00E5FFL, overlay.highlightColorArgb)
        assertEquals(0.25f, overlay.y, 0.001f)
        assertEquals("TYPEWRITER", overlay.animationType)
    }
}
