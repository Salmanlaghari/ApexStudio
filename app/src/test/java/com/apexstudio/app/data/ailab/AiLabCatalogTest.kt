package com.apexstudio.app.data.ailab

import com.apexstudio.app.ai.AiAvailability
import com.apexstudio.app.ai.AiFeatureAvailability
import com.apexstudio.app.ai.AiFeatureId
import com.apexstudio.app.ai.AiFeatureRegistry
import com.apexstudio.app.ui.screens.editor.aiToolActionForId
import org.junit.Assert.*
import org.junit.Test

/** Pure JVM tests pinning Tier A to the repo's real AI inventory. */
class AiLabCatalogTest {

    private val inventory: List<AiFeatureAvailability> = AiFeatureId.entries.map {
        AiFeatureAvailability(it, AiAvailability.READY, "Local backend available")
    }

    @Test
    fun `every shipped feature is mapped exactly once`() {
        val caps = AiLabCatalog.capabilities(inventory)
        assertEquals(AiFeatureId.entries.size, caps.size)
        assertEquals(21, caps.size)
        assertEquals(AiFeatureId.entries.toSet(), caps.map { it.id }.toSet())
        assertEquals(caps.size, caps.map { it.id.name }.distinct().size)
        assertTrue(caps.all { it.group in AiLabCatalog.GROUPS })
        assertEquals(setOf("Smart editing", "Subtitles", "Face & pose", "Background", "Enhance", "Safety"),
            caps.map { it.group }.toSet())
    }

    @Test
    fun `routes are exactly the existing editor actions`() {
        // aiToolActionForId is the repo's real destination resolver (internal, same module).
        val repoRouted = AiFeatureId.entries.filter { aiToolActionForId(it.name) != null }.toSet()
        assertEquals(repoRouted, AiLabCatalog.ROUTES.keys)
        assertEquals(10, repoRouted.size)
        assertEquals(4, AiLabCatalog.Route.entries.size)
        assertTrue(AiLabCatalog.capabilities(inventory).none {
            it.route == null && it.id.name == "BACKGROUND_REPLACE"
        })
        // Workspaces must be real EditorScreen entry workspaces on main:
        // "ai" opens the AiTools panel; the other three open their panels.
        assertEquals(setOf("ai", "captions", "hd-enhance", "bg-removal"),
            AiLabCatalog.Route.entries.map { it.workspace }.toSet())
    }

    @Test
    fun `titles and summaries come from the real registry descriptions`() {
        AiLabCatalog.capabilities(inventory).forEach { c ->
            val d = AiFeatureRegistry.descriptions.getValue(c.id)
            assertEquals(d.title, c.title)
            assertEquals(d.summary, c.summary)
            assertTrue(c.title.isNotBlank() && c.summary.isNotBlank())
        }
    }

    @Test
    fun `status is neutral and never claims a non-ready backend works`() {
        assertEquals("Available", AiLabCatalog.statusOf(AiAvailability.READY))
        assertEquals("Optional model needed", AiLabCatalog.statusOf(AiAvailability.MODEL_REQUIRED))
        assertEquals("Model not installed", AiLabCatalog.statusOf(AiAvailability.MODEL_MISSING))
        assertEquals("Not available yet", AiLabCatalog.statusOf(AiAvailability.ENGINE_UNAVAILABLE))
        val caps = AiLabCatalog.capabilities(listOf(
            AiFeatureAvailability(AiFeatureId.SUBTITLES, AiAvailability.MODEL_MISSING, "Whisper files are missing")
        ))
        assertEquals("Model not installed", caps.single().status)
        assertEquals("Whisper files are missing", caps.single().detail)
        assertFalse(AiLabCatalog.HONESTY_NOTICE.contains("working"))
        assertTrue(AiLabCatalog.HONESTY_NOTICE.contains("not permission"))
    }

    @Test
    fun `13 pinned files and only 3 bundled by default`() {
        assertEquals(13, AiLabCatalog.PINNED_MODEL_PATHS.size)
        assertEquals(13, AiLabCatalog.PINNED_MODEL_PATHS.toSet().size)
        assertEquals(3, AiLabCatalog.BUNDLED_BY_DEFAULT.size)
        assertTrue(AiLabCatalog.BUNDLED_BY_DEFAULT.all { it in AiLabCatalog.PINNED_MODEL_PATHS })
        assertEquals(listOf("style_transfer/candy-9.onnx"), AiLabCatalog.DEBUG_ONLY_MODEL_PATHS)
        assertTrue(AiLabCatalog.PINNED_MODEL_PATHS.all { it.startsWith("mediapipe/") ||
            it.startsWith("whisper/") || it.startsWith("alignment/") ||
            it.startsWith("super_resolution/") || it.startsWith("background_removal/") })
        // Registry requirements never invent an unlisted model file.
        AiFeatureId.entries.forEach { id ->
            AiLabCatalog.modelFilesOf(id).forEach { file ->
                assertTrue("$id -> $file",
                    (AiLabCatalog.PINNED_MODEL_PATHS + AiLabCatalog.DEBUG_ONLY_MODEL_PATHS)
                        .any { it.endsWith("/$file") })
            }
        }
    }

    @Test
    fun `every capability stays strictly offline`() {
        val caps = AiLabCatalog.capabilities(inventory)
        assertTrue(caps.all { it.offline })
        assertTrue(caps.all { !it.needsNetwork })
        assertFalse(AiLabCatalog.violatesNoNetworkRule(caps))
        assertTrue(AiLabCatalog.summary(inventory).endsWith("0 network calls"))
        assertTrue(AiLabCatalog.summary(inventory).contains("21/21 local backends ready"))
        assertTrue(AiLabCatalog.summary(inventory).contains("10 editor actions"))
        assertTrue(AiLabCatalog.summary(inventory).contains("13 integrity-pinned files"))
    }

    @Test
    fun `informational features get no action button`() {
        val caps = AiLabCatalog.capabilities(inventory)
        val candy = AiLabCatalog.capabilities(inventory)
            .first { it.id == AiFeatureId.ONNX_STYLE_TRANSFER }
        assertEquals("candy-9.onnx", candy.modelFiles.single())
        assertTrue(AiLabCatalog.DEBUG_ONLY_MODEL_PATHS.any { it.endsWith(candy.modelFiles.single()) })
        assertFalse(candy.bundledByDefault)
        listOf(AiFeatureId.GESTURE_CONTROL, AiFeatureId.CONTENT_MODERATION,
            AiFeatureId.ONNX_STYLE_TRANSFER, AiFeatureId.MEDIAPIPE_HAND).forEach { id ->
            assertNull("$id should be informational", caps.first { it.id == id }.route)
        }
        assertTrue(caps.first { it.id == AiFeatureId.BACKGROUND_REPLACE }.bundledByDefault)
        assertTrue(caps.first { it.id == AiFeatureId.ONNX_UPSCALING }.bundledByDefault)
    }
}
