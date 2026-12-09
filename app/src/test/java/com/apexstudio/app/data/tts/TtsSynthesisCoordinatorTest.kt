package com.apexstudio.app.data.tts

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Locale

/** Fake engine: configurable success / failure / empty-output behaviour. */
class FakeTtsSynthesizer(
    private val initResult: TtsInitResult = TtsInitResult.Ready,
    private val mode: Mode = Mode.Success
) : TtsSynthesizer {

    enum class Mode { Success, Fail, EmptyFile, NoFile }

    var synthesizeCalls = 0
    var lastText: String? = null
    var lastVoiceId: String? = null

    override suspend fun initialize(): TtsInitResult = initResult

    override suspend fun listVoices(): List<TtsVoice> = listOf(
        TtsVoice(id = "voice-1", locale = Locale.ENGLISH, displayName = "English")
    )

    override fun availabilityFor(locale: Locale): TtsAvailability = TtsAvailability.Available

    override suspend fun synthesize(
        text: String,
        voiceId: String?,
        destination: File
    ): TtsSynthesisResult {
        synthesizeCalls++
        lastText = text
        lastVoiceId = voiceId
        return when (mode) {
            Mode.Success -> {
                destination.parentFile?.mkdirs()
                destination.writeBytes(ByteArray(128) { 1 })
                TtsSynthesisResult.Success(destination)
            }
            Mode.Fail -> {
                destination.parentFile?.mkdirs()
                destination.writeBytes(ByteArray(16) { 1 })
                TtsSynthesisResult.Failed("boom")
            }
            Mode.EmptyFile -> {
                destination.parentFile?.mkdirs()
                destination.writeBytes(ByteArray(0))
                TtsSynthesisResult.Success(destination)
            }
            Mode.NoFile -> TtsSynthesisResult.Success(destination)
        }
    }

    override fun stop() = Unit
    override fun shutdown() = Unit
}

class TtsSynthesisCoordinatorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun destination(): File = File(tempFolder.newFolder("out"), "tts_test.wav")

    @Test
    fun `success returns probed duration and keeps file`() = runTest {
        val fake = FakeTtsSynthesizer()
        val coordinator = TtsSynthesisCoordinator(fake, WavDurationProber { 2500L })
        val dest = destination()
        val outcome = coordinator.generate("  hello  ", "voice-1", dest)
        assertTrue(outcome is TtsGenerationOutcome.Success)
        assertEquals(2500L, (outcome as TtsGenerationOutcome.Success).durationMs)
        assertTrue(dest.exists())
        assertEquals("hello", fake.lastText)
        assertEquals("voice-1", fake.lastVoiceId)
    }

    @Test
    fun `invalid text never reaches the engine`() = runTest {
        val fake = FakeTtsSynthesizer()
        val coordinator = TtsSynthesisCoordinator(fake, WavDurationProber { 1000L })
        val outcome = coordinator.generate("   ", null, destination())
        assertTrue(outcome is TtsGenerationOutcome.InvalidText)
        assertEquals(0, fake.synthesizeCalls)
    }

    @Test
    fun `engine unavailable short circuits`() = runTest {
        val fake = FakeTtsSynthesizer(initResult = TtsInitResult.EngineUnavailable)
        val coordinator = TtsSynthesisCoordinator(fake, WavDurationProber { 1000L })
        val outcome = coordinator.generate("hello", null, destination())
        assertEquals(TtsGenerationOutcome.EngineUnavailable, outcome)
        assertEquals(0, fake.synthesizeCalls)
    }

    @Test
    fun `synthesis failure deletes partial file`() = runTest {
        val fake = FakeTtsSynthesizer(mode = FakeTtsSynthesizer.Mode.Fail)
        val coordinator = TtsSynthesisCoordinator(fake, WavDurationProber { 1000L })
        val dest = destination()
        val outcome = coordinator.generate("hello", null, dest)
        assertTrue(outcome is TtsGenerationOutcome.SynthesisFailed)
        assertFalse(dest.exists())
    }

    @Test
    fun `empty output file is invalid and deleted`() = runTest {
        val fake = FakeTtsSynthesizer(mode = FakeTtsSynthesizer.Mode.EmptyFile)
        val coordinator = TtsSynthesisCoordinator(fake, WavDurationProber { 1000L })
        val dest = destination()
        val outcome = coordinator.generate("hello", null, dest)
        assertEquals(TtsGenerationOutcome.InvalidOutput, outcome)
        assertFalse(dest.exists())
    }

    @Test
    fun `missing output file is invalid`() = runTest {
        val fake = FakeTtsSynthesizer(mode = FakeTtsSynthesizer.Mode.NoFile)
        val coordinator = TtsSynthesisCoordinator(fake, WavDurationProber { 1000L })
        val outcome = coordinator.generate("hello", null, destination())
        assertEquals(TtsGenerationOutcome.InvalidOutput, outcome)
    }

    @Test
    fun `unprobeable output is invalid and deleted`() = runTest {
        val fake = FakeTtsSynthesizer()
        val coordinator = TtsSynthesisCoordinator(fake, WavDurationProber { null })
        val dest = destination()
        val outcome = coordinator.generate("hello", null, dest)
        assertEquals(TtsGenerationOutcome.InvalidOutput, outcome)
        assertFalse(dest.exists())
    }

    @Test
    fun `output files are sanitised and unique named`() {
        assertEquals("abc_123", TtsOutputFiles.sanitizeProjectId("abc 123"))
        assertEquals("", TtsOutputFiles.sanitizeProjectId("!!!"))
        assertEquals("", TtsOutputFiles.sanitizeProjectId(null))
        val dir = TtsOutputFiles.directory(File("/data/files"), "proj/1")
        assertEquals("tts_voiceovers/proj_1", dir.path.removePrefix("/data/files/"))
        val file = TtsOutputFiles.newFile(dir, 123L, "abcd")
        assertEquals("tts_123_abcd.wav", file.name)
    }

    @Test
    fun `wav header probe computes duration from byte rate`() {
        // Minimal WAV: 44.1kHz 16-bit stereo, byteRate 176400, 1s of data.
        val dataBytes = 176_400
        val file = File(tempFolder.root, "probe.wav")
        val header = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray()); header.putInt(36 + dataBytes)
        header.put("WAVE".toByteArray()); header.put("fmt ".toByteArray())
        header.putInt(16); header.putShort(1); header.putShort(2)
        header.putInt(44_100); header.putInt(176_400); header.putShort(4); header.putShort(16)
        header.put("data".toByteArray()); header.putInt(dataBytes)
        file.writeBytes(header.array() + ByteArray(dataBytes))
        assertEquals(1000L, MediaMetadataDurationProber.probeWavHeader(file))
    }
}
