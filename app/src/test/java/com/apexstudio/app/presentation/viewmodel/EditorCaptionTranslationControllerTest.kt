package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.captions.CaptionTranslationDownloadException
import com.apexstudio.app.data.captions.CaptionTranslationPlanner
import com.apexstudio.app.data.captions.CaptionTranslationSegmentException
import com.apexstudio.app.data.captions.CaptionTranslatorEngine
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.TextOverlay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(ExperimentalCoroutinesApi::class)
class EditorCaptionTranslationControllerTest {

    private val mainDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setMainDispatcher() {
        Dispatchers.setMain(mainDispatcher)
    }

    @After
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    private class FakeEngine(
        var downloaded: Boolean = true,
        var downloadFails: Boolean = false,
        var failOnText: Set<String> = emptySet(),
        var failAll: Boolean = false,
        var hangOnTranslate: Boolean = false,
        var onTranslate: (() -> Unit)? = null
    ) : CaptionTranslatorEngine {
        var checkCalls = 0
        var downloadCalls = 0
        var translateCalls = 0
        var closed = false

        override suspend fun isModelDownloaded(source: String, target: String): Boolean {
            checkCalls++
            return downloaded
        }

        override suspend fun downloadModel(source: String, target: String) {
            downloadCalls++
            if (downloadFails) throw CaptionTranslationDownloadException()
            downloaded = true
        }

        override suspend fun translate(source: String, target: String, text: String): String {
            translateCalls++
            onTranslate?.invoke()
            if (hangOnTranslate) delay(Long.MAX_VALUE)
            if (failAll || text in failOnText) throw CaptionTranslationSegmentException()
            return "T:$text"
        }

        override fun close() {
            closed = true
        }
    }

    private fun caption(id: String, text: String, start: Long, end: Long) =
        TextOverlay.of(text = text).copy(
            id = id, presetId = "caption_auto", startMs = start, endMs = end
        )

    private fun translated(id: String, text: String, language: String) =
        TextOverlay.of(text = text).copy(
            id = id,
            presetId = CaptionTranslationPlanner.TRANSLATED_PRESET_ID,
            captionLanguage = language,
            startMs = 0L,
            endMs = 100L
        )

    private fun viewModelWith(
        engine: FakeEngine,
        overlays: List<TextOverlay>
    ): EditorViewModel {
        val vm = EditorViewModel()
        vm.captionTranslateEngineFactory = { engine }
        val clip = MediaClip(
            id = "video", name = "video", uri = "file:///video.mp4",
            durationMs = 10_000L, trimEndMs = 10_000L, textOverlays = overlays
        )
        vm._state.update {
            it.copy(
                project = Project("p", "p", 10_000L, clips = listOf(clip)),
                selectedClipId = "video"
            )
        }
        vm.setCaptionTranslateSource("en")
        vm.setCaptionTranslateTarget("ur")
        return vm
    }

    private fun clipOf(vm: EditorViewModel) =
        vm.state.value.project!!.clips.single { it.id == "video" }

    private fun translatedOverlays(vm: EditorViewModel) =
        clipOf(vm).textOverlays.filter {
            it.presetId == CaptionTranslationPlanner.TRANSLATED_PRESET_ID
        }

    @Test
    fun `happy path adds a translated lane and leaves originals untouched`() {
        val engine = FakeEngine()
        val originals = listOf(
            caption("a", "Hello there", 0L, 999L),
            caption("b", "General Kenobi", 1500L, 2600L)
        )
        val vm = viewModelWith(engine, originals)

        vm.requestCaptionTranslation("video")

        val state = vm.captionTranslateUi.value
        assertEquals(CaptionTranslatePhase.DONE, state.phase)
        assertEquals(2, state.segmentsAdded)
        assertEquals(0, state.segmentsFailed)

        val clip = clipOf(vm)
        assertEquals(
            originals,
            clip.textOverlays.filter { it.presetId == "caption_auto" }
        )
        val lane = translatedOverlays(vm)
        assertEquals(listOf("T:Hello there", "T:General Kenobi"), lane.map { it.text })
        assertTrue(lane.all { it.captionLanguage == "ur" })
        // Timings reused (half-open form of the original windows).
        assertEquals(0L, lane[0].startMs)
        assertEquals(1000L, lane[0].endMs)
        assertEquals(1500L, lane[1].startMs)
        assertEquals(2601L, lane[1].endMs)
        assertEquals(1, vm.undoStack.size)
        assertTrue(engine.closed)
    }

    @Test
    fun `missing pack stops at confirmation and downloads nothing`() {
        val engine = FakeEngine(downloaded = false)
        val vm = viewModelWith(engine, listOf(caption("a", "Hello", 0L, 999L)))

        vm.requestCaptionTranslation("video")

        assertEquals(
            CaptionTranslatePhase.NEEDS_DOWNLOAD_CONFIRM,
            vm.captionTranslateUi.value.phase
        )
        assertEquals(0, engine.downloadCalls)
        assertEquals(0, engine.translateCalls)
        assertTrue(translatedOverlays(vm).isEmpty())
    }

    @Test
    fun `confirm downloads once then translates`() {
        val engine = FakeEngine(downloaded = false)
        val vm = viewModelWith(engine, listOf(caption("a", "Hello", 0L, 999L)))

        vm.requestCaptionTranslation("video")
        vm.confirmCaptionTranslationDownload()

        assertEquals(1, engine.downloadCalls)
        assertEquals(CaptionTranslatePhase.DONE, vm.captionTranslateUi.value.phase)
        assertEquals(listOf("T:Hello"), translatedOverlays(vm).map { it.text })
    }

    @Test
    fun `download failure reports and applies nothing`() {
        val engine = FakeEngine(downloaded = false, downloadFails = true)
        val vm = viewModelWith(engine, listOf(caption("a", "Hello", 0L, 999L)))

        vm.requestCaptionTranslation("video")
        vm.confirmCaptionTranslationDownload()

        assertEquals(CaptionTranslatePhase.FAILED, vm.captionTranslateUi.value.phase)
        assertEquals(0, engine.translateCalls)
        assertTrue(translatedOverlays(vm).isEmpty())
        assertTrue(vm.undoStack.isEmpty())
    }

    @Test
    fun `partial failure keeps successes and reports the rest`() {
        val engine = FakeEngine(failOnText = setOf("General Kenobi"))
        val vm = viewModelWith(
            engine,
            listOf(
                caption("a", "Hello there", 0L, 999L),
                caption("b", "General Kenobi", 1500L, 2600L),
                caption("c", "Third phrase", 3000L, 4000L)
            )
        )

        vm.requestCaptionTranslation("video")

        val state = vm.captionTranslateUi.value
        assertEquals(CaptionTranslatePhase.DONE, state.phase)
        assertEquals(2, state.segmentsAdded)
        assertEquals(1, state.segmentsFailed)
        assertEquals(
            listOf("T:Hello there", "T:Third phrase"),
            translatedOverlays(vm).map { it.text }
        )
    }

    @Test
    fun `all segments failing keeps the previous translated lane`() {
        val engine = FakeEngine(failAll = true)
        val old = translated("old", "پرانا", "ur")
        val vm = viewModelWith(
            engine,
            listOf(caption("a", "Hello", 0L, 999L), old)
        )

        vm.requestCaptionTranslation("video")

        assertEquals(CaptionTranslatePhase.FAILED, vm.captionTranslateUi.value.phase)
        assertEquals(listOf(old), translatedOverlays(vm))
        assertTrue(vm.undoStack.isEmpty())
    }

    @Test
    fun `same language is rejected before any engine call`() {
        val engine = FakeEngine()
        val vm = viewModelWith(engine, listOf(caption("a", "Hello", 0L, 999L)))
        vm.setCaptionTranslateTarget("en")

        vm.requestCaptionTranslation("video")

        assertEquals(CaptionTranslatePhase.FAILED, vm.captionTranslateUi.value.phase)
        assertEquals(0, engine.checkCalls)
        assertEquals(0, engine.translateCalls)
    }

    @Test
    fun `re-translation replaces the previous translated lane`() {
        val engine = FakeEngine()
        val vm = viewModelWith(
            engine,
            listOf(
                caption("a", "Hello there", 0L, 999L),
                caption("b", "General Kenobi", 1500L, 2600L)
            )
        )

        vm.requestCaptionTranslation("video")
        assertEquals(2, translatedOverlays(vm).size)

        vm.setCaptionTranslateTarget("hi")
        vm.requestCaptionTranslation("video")

        val lane = translatedOverlays(vm)
        assertEquals(2, lane.size)
        assertTrue(lane.all { it.captionLanguage == "hi" })
    }

    @Test
    fun `captions changing mid-job blocks the apply`() {
        lateinit var vmRef: EditorViewModel
        val engine = FakeEngine(onTranslate = {
            // Simulate the user editing a caption while translation runs.
            vmRef._state.update { state ->
                val project = state.project!!
                val clip = project.clips.single()
                state.copy(
                    project = project.copy(
                        clips = listOf(
                            clip.copy(
                                textOverlays = clip.textOverlays.map {
                                    if (it.id == "a") it.copy(text = "Edited") else it
                                }
                            )
                        )
                    )
                )
            }
        })
        val vm = viewModelWith(engine, listOf(caption("a", "Hello", 0L, 999L)))
        vmRef = vm

        vm.requestCaptionTranslation("video")

        assertEquals(CaptionTranslatePhase.FAILED, vm.captionTranslateUi.value.phase)
        assertTrue(translatedOverlays(vm).isEmpty())
    }

    @Test
    fun `cancel mid-translation applies nothing and returns to idle`() {
        val engine = FakeEngine(hangOnTranslate = true)
        val vm = viewModelWith(engine, listOf(caption("a", "Hello", 0L, 999L)))

        vm.requestCaptionTranslation("video")
        assertEquals(
            CaptionTranslatePhase.TRANSLATING,
            vm.captionTranslateUi.value.phase
        )

        vm.cancelCaptionTranslation()

        assertEquals(CaptionTranslatePhase.IDLE, vm.captionTranslateUi.value.phase)
        assertTrue(translatedOverlays(vm).isEmpty())
        assertTrue(vm.undoStack.isEmpty())
    }

    @Test
    fun `clear removes only the translated lane`() {
        val engine = FakeEngine()
        val manual = TextOverlay.of(text = "Manual title").copy(id = "m")
        val vm = viewModelWith(
            engine,
            listOf(
                caption("a", "Hello", 0L, 999L),
                translated("t", "ہیلو", "ur"),
                manual
            )
        )

        vm.clearTranslatedCaptions("video")

        val remaining = clipOf(vm).textOverlays
        assertTrue(translatedOverlays(vm).isEmpty())
        assertTrue(remaining.any { it.id == "a" })
        assertTrue(remaining.any { it.id == "m" })
    }
}
