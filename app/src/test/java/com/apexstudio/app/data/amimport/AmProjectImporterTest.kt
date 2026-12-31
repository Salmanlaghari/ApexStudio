package com.apexstudio.app.data.amimport

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.KeyframeCurve
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Synthetic fixtures authored for this importer (no real user
 * projects): a scene with an animated photo layer, text, a solid
 * shape, a bookmark, one mappable effect, one unmappable effect, a
 * hidden layer and a mask layer.
 */
class AmProjectImporterTest {

    private class FakeSink : AmProjectImporter.AmImportSink {
        val storedMedia = mutableListOf<String>()
        val shapeSpecs = mutableListOf<AmProjectImporter.AmShapeImageSpec>()

        override fun storeMedia(fileName: String, input: InputStream): String {
            input.readBytes()
            storedMedia += fileName
            return "file:///stored/$fileName"
        }

        override fun storeShapeImage(
            spec: AmProjectImporter.AmShapeImageSpec
        ): String {
            shapeSpecs += spec
            return "file:///shape/${spec.kind}-${shapeSpecs.size}.png"
        }
    }

    private val sceneXml = """
        <?xml version='1.0' encoding='UTF-8' ?>
        <scene title="My Edit" width="1080" height="1920" exportWidth="1080"
               exportHeight="1920" bgcolor="#ff101010" totalTime="4000" fps="30">
          <media uri="content://media/external/images/media/42" filename="photo.jpg"
                 type="image/jpeg" width="1080" height="1920" />
          <bookmark t="1000" />
          <shape id="1" label="photo.jpg" startTime="0" endTime="4000"
                 fillType="media" fillImage="content://media/external/images/media/42" s=".rect">
            <transform>
              <location>
                <kf t="0" v="540,960,0" e="cubicBezier 0.42 0.0 1.0 1.0" />
                <kf t="1" v="540,800,0" />
              </location>
              <scale value="1,1" />
              <opacity value="1" />
            </transform>
            <effect id="com.example.effects.gaussianblur">
              <property name="radius" type="float" value="25" />
            </effect>
            <effect id="com.example.effects.tile">
              <property name="count" type="float" value="4" />
            </effect>
            <property name="size" type="vec2" value="540,960" />
          </shape>
          <shape id="2" label="Bar" startTime="500" endTime="3500"
                 fillType="color" s=".roundrect">
            <transform>
              <location value="540,1700,0" />
              <scale value="1,1" />
              <opacity value="0.8" />
            </transform>
            <fillColor value="#ff3366ff" />
            <property name="size" type="vec2" value="400,60" />
            <property name="cornerRadius" type="float" value="30" />
          </shape>
          <text id="3" label="Hello" startTime="0" endTime="2000" fillType="color"
                size="54" font="googlefonts?name=Poppins&amp;weight=700" align="center">
            <transform>
              <location value="540,300,0" />
              <scale value="2,2" />
            </transform>
            <fillColor value="#ffffffff" />
            <content>Hello world</content>
          </text>
          <shape id="4" label="Secret" startTime="0" endTime="4000" hidden="true"
                 fillType="color" s=".rect">
            <transform><location value="540,960,0" /></transform>
            <fillColor value="#ffff0000" />
            <property name="size" type="vec2" value="100,100" />
          </shape>
          <shape id="5" label="Masky" startTime="0" endTime="4000" blending="mask"
                 fillType="color" s=".rect">
            <transform><location value="540,960,0" /></transform>
            <fillColor value="#ffffffff" />
            <property name="size" type="vec2" value="100,100" />
          </shape>
        </scene>
    """.trimIndent()

    private fun importXml(xml: String, sink: FakeSink = FakeSink()): AmProjectImporter.Result =
        AmProjectImporter.importStream(
            ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)), sink, nowMs = 1234L
        )

    @Test
    fun mapsLayersTextShapeMarkersAndReportsHonestly() {
        val sink = FakeSink()
        val result = importXml(sceneXml, sink)
        assertTrue(result is AmProjectImporter.Result.Ok)
        val ok = result as AmProjectImporter.Result.Ok
        val project = ok.project

        assertEquals("My Edit", project.name)
        assertEquals(4000L, project.durationMs)
        assertEquals(30, project.fps)
        assertEquals(1080f / 1920f, project.videoAspectRatio!!, 0.001f)
        assertEquals(1, project.markers.size)
        assertEquals(1000L, project.markers[0].timeMs)

        // Carrier background + photo overlay + shape overlay.
        assertEquals(3, project.clips.size)
        val carrier = project.clips[0]
        assertEquals(ClipType.IMAGE, carrier.type)
        assertEquals(0, carrier.trackIndex)
        assertEquals(4000L, carrier.trimEndMs)

        // Text rides on the carrier with mapped font/colour/timing.
        assertEquals(1, carrier.textOverlays.size)
        val text = carrier.textOverlays[0]
        assertEquals("Hello world", text.text)
        assertEquals("poppins", text.fontFamily)
        assertTrue(text.isBold)
        assertEquals(0.5f, text.x, 0.001f)
        assertEquals(300f / 1920f, text.y, 0.001f)
        assertEquals(2000L, text.endMs)

        val photo = project.clips[1]
        assertEquals(ClipType.OVERLAY, photo.type)
        assertEquals("content://media/external/images/media/42", photo.uri)
        // size holds half-extents: 2 * 540 * 1 / 1080 = full width (1.0),
        // preserved directly now that overlays support up to 10.0x (1000%)
        // in both preview and export without clamping at 0.9.
        assertEquals(1.0f, photo.pipScale, 0.001f)
        assertTrue(ok.report.approximated.any { it.contains("Blur on") && it.contains("photo.jpg") })
        assertTrue(ok.report.approximated.filter { it.contains("photo.jpg") }.all { it.contains("Blur on") })
        // Animated location became keyframes; the easing declared on
        // the first keyframe describes the segment, so it lands on
        // the second Apex keyframe as a cubic bezier.
        assertEquals(2, photo.keyframes.keyframes.size)
        val last = photo.keyframes.keyframes.last()
        assertEquals(4000L, last.timeMs)
        assertEquals(800f / 1920f, last.translateY, 0.001f)
        assertEquals(KeyframeCurve.BEZIER, last.curve)
        assertEquals(0.42f, last.bezierCp1X!!, 0.001f)
        // Gaussian blur mapped to the built-in blur effect.
        assertEquals(
            com.apexstudio.app.domain.model.StylisticEffectType.GAUSSIAN_BLUR,
            photo.gpuFilterConfig.stylisticEffect
        )

        val bar = project.clips[2]
        assertEquals(500L, bar.timelineOffsetMs)
        assertEquals(0.8f, bar.pipOpacity, 0.001f)
        assertTrue(sink.shapeSpecs.any { it.kind == "roundrect" })

        // Honest report: tile effect, hidden and mask layers named.
        assertTrue(ok.report.skipped.any { it.contains("tile") })
        assertTrue(ok.report.skipped.any { it.contains("Secret") })
        assertTrue(ok.report.skipped.any { it.contains("Masky") })
        assertTrue(ok.report.imported.any { it.contains("Hello") })
        assertTrue(ok.report.importedCount >= 4)
    }

    @Test
    fun packageImportStoresEmbeddedMediaAndReportsFonts() {
        val packageScene = """
            <?xml version='1.0' encoding='UTF-8' ?>
            <scene title="Packed" width="1080" height="1080" bgcolor="#ff000000"
                   totalTime="3000" fps="30">
              <media uri="am:ABC123.jpg" filename="pic.jpg" type="image/jpeg"
                     width="1080" height="1080" />
              <media uri="am:SONG1.mp3" filename="song.mp3" type="audio/mpeg"
                     duration="3000000" />
              <audio id="9" label="song.mp3" startTime="0" endTime="3000"
                     src="am:SONG1.mp3" inTime="0" outTime="3000" />
              <shape id="1" label="pic.jpg" startTime="0" endTime="3000"
                     fillType="media" fillImage="am:ABC123.jpg" s=".rect">
                <transform><location value="540,540,0" /></transform>
                <property name="size" type="vec2" value="540,540" />
              </shape>
            </scene>
        """.trimIndent()
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            zip.putNextEntry(ZipEntry("media/ABC123.jpg"))
            zip.write(byteArrayOf(1, 2, 3))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("media/SONG1.mp3"))
            zip.write(byteArrayOf(4, 5, 6))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("fonts/Fancy.ttf"))
            zip.write(byteArrayOf(7))
            zip.closeEntry()
            // A traversal attempt must be reduced to a plain basename.
            zip.putNextEntry(ZipEntry("../../evil.mp4"))
            zip.write(byteArrayOf(8))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("scene.xml"))
            zip.write(packageScene.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write("{}".toByteArray())
            zip.closeEntry()
        }
        val sink = FakeSink()
        val result = AmProjectImporter.importStream(
            ByteArrayInputStream(bytes.toByteArray()), sink, nowMs = 99L
        )
        assertTrue(result is AmProjectImporter.Result.Ok)
        val ok = result as AmProjectImporter.Result.Ok
        assertEquals(listOf("ABC123.jpg", "SONG1.mp3", "evil.mp4"), sink.storedMedia)
        val photo = ok.project.clips.first { it.type == ClipType.OVERLAY }
        assertEquals("file:///stored/ABC123.jpg", photo.uri)
        assertEquals(1, ok.project.audioTracks.size)
        assertEquals("file:///stored/SONG1.mp3", ok.project.audioTracks[0].uri)
        assertTrue(ok.report.skipped.any { it.contains("font") })
    }

    @Test
    fun bareXmlWithMissingMediaKeepsPlaceholderAndSaysSo() {
        val xml = """
            <scene title="NoMedia" width="720" height="1280" totalTime="2000" fps="30">
              <media uri="am:DEADBEEF.jpg" filename="gone.jpg" type="image/jpeg"
                     width="720" height="1280" />
              <shape id="1" label="gone.jpg" startTime="0" endTime="2000"
                     fillType="media" fillImage="am:DEADBEEF.jpg" s=".rect">
                <transform><location value="360,640,0" /></transform>
                <property name="size" type="vec2" value="360,640" />
              </shape>
            </scene>
        """.trimIndent()
        val result = importXml(xml)
        assertTrue(result is AmProjectImporter.Result.Ok)
        val ok = result as AmProjectImporter.Result.Ok
        val placeholder = ok.project.clips.first { it.type == ClipType.OVERLAY }
        assertEquals("", placeholder.uri)
        assertTrue(ok.report.approximated.any { it.contains("gone.jpg") })
        // A placeholder is not counted as brought in.
        assertTrue(ok.report.imported.none { it.contains("gone.jpg") })
    }

    @Test
    fun groupLayersAreFlattenedWithTimeOffset() {
        val xml = """
            <scene title="Grouped" width="1080" height="1920" totalTime="4000" fps="30">
              <embedScene id="10" label="Group 1" startTime="1000" endTime="3000"
                          fillType="intrinsic">
                <transform><location value="540,960,0" /></transform>
                <scene title="" width="1080" height="1920" totalTime="2000" fps="30">
                  <text id="11" label="Inside" startTime="0" endTime="2000"
                        fillType="color" size="40" align="center">
                    <transform><location value="540,960,0" /></transform>
                    <fillColor value="#ffffffff" />
                    <content>Inside group</content>
                  </text>
                </scene>
              </embedScene>
            </scene>
        """.trimIndent()
        val result = importXml(xml)
        assertTrue(result is AmProjectImporter.Result.Ok)
        val ok = result as AmProjectImporter.Result.Ok
        val carrier = ok.project.clips[0]
        assertEquals(1, carrier.textOverlays.size)
        assertEquals(1000L, carrier.textOverlays[0].startMs)
        assertEquals(3000L, carrier.textOverlays[0].endMs)
        assertEquals(0.5f, carrier.textOverlays[0].x, 0.001f)
        assertEquals(0.5f, carrier.textOverlays[0].y, 0.001f)
    }

    @Test
    fun xxeAndDoctypeAreRejected() {
        val xml = """
            <?xml version="1.0"?>
            <!DOCTYPE scene [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]>
            <scene title="&xxe;" width="1080" height="1920" totalTime="1000" fps="30">
            </scene>
        """.trimIndent()
        val result = importXml(xml)
        assertTrue(result is AmProjectImporter.Result.Error)
    }

    @Test
    fun oversizedSceneInPackageIsRejected() {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            zip.putNextEntry(ZipEntry("scene.xml"))
            val chunk = ByteArray(1024 * 1024) { 'a'.code.toByte() }
            repeat(17) { zip.write(chunk) }
            zip.closeEntry()
        }
        val result = AmProjectImporter.importStream(
            ByteArrayInputStream(bytes.toByteArray()), FakeSink(), nowMs = 1L
        )
        assertTrue(result is AmProjectImporter.Result.Error)
    }

    @Test
    fun notAProjectFileIsRejectedPlainly() {
        val result = importXml("<html><body>hello</body></html>")
        assertTrue(result is AmProjectImporter.Result.Error)
        val error = result as AmProjectImporter.Result.Error
        assertTrue(error.reason.contains("does not look like"))
    }

    @Test
    fun rotationSpinUnwrapsAcross180AndHugeTimesAreClamped() {
        val xml = """
            <scene title="Spin" width="1080" height="1920"
                   totalTime="999999999999" fps="30">
              <shape id="1" label="Bar" startTime="0" endTime="999999999999"
                     fillType="color" s=".rect">
                <transform>
                  <location value="540,960,0" />
                  <rotation>
                    <kf t="0" v="170" />
                    <kf t="1" v="190" />
                  </rotation>
                </transform>
                <fillColor value="#ffffffff" />
                <property name="size" type="vec2" value="100,100" />
              </shape>
              <text id="2" label="BadFont" startTime="0" endTime="1000"
                    fillType="color" size="40"
                    font="googlefonts?name=100%zz&amp;weight=400" align="center">
                <transform><location value="540,300,0" /></transform>
                <fillColor value="#ffffffff" />
                <content>Still imports</content>
              </text>
            </scene>
        """.trimIndent()
        val result = importXml(xml)
        assertTrue(result is AmProjectImporter.Result.Ok)
        val ok = result as AmProjectImporter.Result.Ok
        // 12-hour cap, no overflow into negative/nonsense times.
        assertEquals(12L * 60 * 60 * 1000, ok.project.durationMs)
        val bar = ok.project.clips.first { it.type == ClipType.OVERLAY }
        val rotations = bar.keyframes.keyframes.map { it.rotationDeg }
        assertEquals(listOf(170f, 190f), rotations)
        // Malformed font escape does not abort the import.
        assertEquals(1, ok.project.clips[0].textOverlays.size)
    }
}
