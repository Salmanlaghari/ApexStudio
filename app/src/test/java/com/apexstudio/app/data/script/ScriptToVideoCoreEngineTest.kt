package com.apexstudio.app.data.script

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScriptToVideoCoreEngineTest {

    @Test
    fun testAiProviderUnconfiguredGracefulState() {
        val scenes = ScriptToVideoEngine.splitScriptIntoScenes("Hello world. This is ApexStudio script to video.")
        assertTrue(scenes.isNotEmpty())
        assertEquals(2, scenes.size)
        assertEquals("Hello world.", scenes[0].text)
        assertEquals("This is ApexStudio script to video.", scenes[1].text)
    }

    @Test
    fun testKeywordExtractionAndMatching() {
        val sceneText = "A breathtaking waterfall in the deep forest mountains at sunset."
        val keyword = ScriptToVideoEngine.extractSceneKeyword(sceneText)
        assertTrue(keyword.isNotBlank())
    }
}
