package com.apexstudio.app.data.amimport

import com.apexstudio.app.data.amimport.AmSceneParser.AmEffect
import com.apexstudio.app.data.amimport.AmSceneParser.AmLayer
import com.apexstudio.app.data.amimport.AmSceneParser.AmLayerKind
import com.apexstudio.app.data.amimport.AmSceneParser.AmMedia
import com.apexstudio.app.data.amimport.AmSceneParser.AmScene
import com.apexstudio.app.domain.model.AudioTrack
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.GpuFilterConfig
import com.apexstudio.app.domain.model.Keyframe
import com.apexstudio.app.domain.model.KeyframeCurve
import com.apexstudio.app.domain.model.KeyframeTrack
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.OverlayBlend
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.SpeedPoint
import com.apexstudio.app.domain.model.StylisticEffectType
import com.apexstudio.app.domain.model.TextOverlay
import com.apexstudio.app.domain.model.TimelineMarker
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.PushbackInputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.roundToLong

/**
 * Imports a project made in another editor from its `.xml` scene file
 * or its `.alight` package (a ZIP holding `scene.xml` plus embedded
 * media and fonts) and maps the common subset onto ApexStudio's own
 * project model: layers and timing, position / scale / rotation /
 * opacity with keyframes and easing, text, solid shapes, audio,
 * bookmarks (as timeline markers) and the basic colour / blur /
 * sharpen / vignette effects that have a real equivalent here.
 *
 * Everything runs on-device and offline. Import always creates a
 * NEW project with a fresh id — it never overwrites anything.
 *
 * Honesty contract: the returned [ImportReport] lists, in plain
 * language, what was imported, what was approximated (and how), and
 * what was skipped (with names). Anything this importer cannot
 * reproduce is named there instead of being silently dropped or
 * faked.
 *
 * Security: untrusted input throughout. ZIP entry count, per-entry
 * and total uncompressed sizes are capped while streaming (zip-bomb
 * defence), entry names are reduced to a sanitised basename before
 * they reach storage (no path traversal), only known media
 * extensions are stored, and the XML parser refuses DOCTYPE /
 * external entities. All work is blocking IO + CPU: callers must run
 * this off the main thread.
 */
object AmProjectImporter {

    private const val MAX_ZIP_ENTRIES = 512

    /** Preview/export overlay scale contract (MediaClipPipScale.MAX). */
    private const val OVERLAY_MAX_SCALE = 10.0f
    private const val MAX_UNION_KEYFRAMES = 1000
    private const val MAX_MEDIA_ENTRY_BYTES = 256L * 1024 * 1024
    private const val MAX_TOTAL_MEDIA_BYTES = 512L * 1024 * 1024

    private val MEDIA_EXTENSIONS = setOf(
        "mp4", "mov", "mkv", "webm", "3gp",
        "jpg", "jpeg", "png", "webp", "gif", "bmp",
        "mp3", "m4a", "wav", "ogg", "aac", "flac"
    )
    private val FONT_EXTENSIONS = setOf("ttf", "otf", "woff", "woff2")

    /** A solid shape the importer asks storage to render as a picture. */
    data class AmShapeImageSpec(
        /** rect / roundrect / circle / triangle / line */
        val kind: String,
        val fillArgb: Long,
        val gradientStartArgb: Long? = null,
        val gradientEndArgb: Long? = null,
        /** width / height of the shape box. */
        val aspect: Float = 1f,
        /** Corner radius as a fraction of the box width (0..0.5). */
        val cornerRadiusFraction: Float = 0f
    )

    /**
     * Where imported files go. Implementations write into app-private
     * storage and return a URI string the editor can open, or null on
     * failure (the item is then reported honestly, never faked).
     * [storeMedia] must consume [input] fully or throw; the stream is
     * already size-capped by the importer.
     */
    interface AmImportSink {
        fun storeMedia(fileName: String, input: InputStream): String?
        fun storeShapeImage(spec: AmShapeImageSpec): String?
    }

    /** Plain-language account of an import. Counts are the list sizes. */
    data class ImportReport(
        val imported: List<String> = emptyList(),
        val approximated: List<String> = emptyList(),
        val skipped: List<String> = emptyList()
    ) {
        val importedCount: Int get() = imported.size
        val approximatedCount: Int get() = approximated.size
        val skippedCount: Int get() = skipped.size
    }

    sealed class Result {
        data class Ok(val project: Project, val report: ImportReport) : Result()
        data class Error(val reason: String) : Result()
    }

    /** Thrown when a size cap is exceeded; sinks must let it propagate. */
    internal class TooLargeException : Exception()

    /** Counting stream that hard-fails past [capBytes] actually read. */
    private class BoundedInputStream(
        private val delegate: InputStream,
        private val capBytes: Long,
        private val totalCounter: LongArray,
        private val totalCapBytes: Long
    ) : InputStream() {
        private var readSoFar = 0L

        override fun read(): Int {
            val b = delegate.read()
            if (b >= 0) count(1)
            return b
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            val n = delegate.read(buffer, offset, length)
            if (n > 0) count(n.toLong())
            return n
        }

        private fun count(n: Long) {
            readSoFar += n
            totalCounter[0] += n
            if (readSoFar > capBytes || totalCounter[0] > totalCapBytes) {
                throw TooLargeException()
            }
        }
    }

    /**
     * Import from [input], auto-detecting a ZIP package vs a bare XML
     * scene by content (not by file name). Blocking: call off the
     * main thread.
     */
    fun importStream(input: InputStream, sink: AmImportSink, nowMs: Long): Result {
        return try {
            val pushback = PushbackInputStream(input, 4)
            val head = ByteArray(4)
            var headLen = 0
            while (headLen < 4) {
                val n = pushback.read(head, headLen, 4 - headLen)
                if (n < 0) break
                headLen += n
            }
            if (headLen > 0) pushback.unread(head, 0, headLen)
            val isZip = headLen >= 2 && head[0] == 'P'.code.toByte() &&
                head[1] == 'K'.code.toByte()
            if (isZip) importPackage(pushback, sink, nowMs)
            else importSceneXml(readBounded(pushback, AmSceneParser.MAX_XML_BYTES), sink, nowMs)
        } catch (e: TooLargeException) {
            Result.Error("This project file is too large to open safely.")
        } catch (e: AmSceneParser.AmParseException) {
            Result.Error(e.message ?: "This file could not be read as a project.")
        } catch (e: Exception) {
            Result.Error("This file could not be read. It may be damaged.")
        }
    }

    private fun readBounded(input: InputStream, capBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val chunk = ByteArray(64 * 1024)
        var total = 0
        while (true) {
            val n = input.read(chunk)
            if (n < 0) break
            total += n
            if (total > capBytes) throw TooLargeException()
            out.write(chunk, 0, n)
        }
        return out.toByteArray()
    }

    private fun importPackage(input: InputStream, sink: AmImportSink, nowMs: Long): Result {
        var sceneXml: ByteArray? = null
        var fallbackXml: ByteArray? = null
        val storedMedia = mutableMapOf<String, String>() // basename -> uri
        val fontNames = mutableListOf<String>()
        val otherEntries = mutableListOf<String>()
        val totalCounter = longArrayOf(0L)
        var entryCount = 0

        ZipInputStream(input).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (++entryCount > MAX_ZIP_ENTRIES) throw TooLargeException()
                val baseName = sanitisedBasename(entry.name)
                if (!entry.isDirectory && baseName != null) {
                    val ext = baseName.substringAfterLast('.', "").lowercase(Locale.US)
                    when {
                        baseName.equals("scene.xml", ignoreCase = true) ->
                            sceneXml = readBounded(zip, AmSceneParser.MAX_XML_BYTES)
                        ext == "xml" && fallbackXml == null ->
                            fallbackXml = readBounded(zip, AmSceneParser.MAX_XML_BYTES)
                        ext in MEDIA_EXTENSIONS -> {
                            val bounded = BoundedInputStream(
                                zip, MAX_MEDIA_ENTRY_BYTES, totalCounter, MAX_TOTAL_MEDIA_BYTES
                            )
                            val uri = runCatching { sink.storeMedia(baseName, bounded) }
                                .getOrElse { e ->
                                    if (e is TooLargeException) throw e
                                    null
                                }
                            if (uri != null) storedMedia[baseName.lowercase(Locale.US)] = uri
                            drain(zip, totalCounter)
                        }
                        ext in FONT_EXTENSIONS -> {
                            fontNames += baseName
                            drain(zip, totalCounter)
                        }
                        baseName.equals("manifest.json", ignoreCase = true) ->
                            drain(zip, totalCounter)
                        else -> {
                            otherEntries += baseName
                            drain(zip, totalCounter)
                        }
                    }
                } else {
                    drain(zip, totalCounter)
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        val xml = sceneXml ?: fallbackXml
            ?: return Result.Error(
                "No project scene was found inside this package. " +
                    "It may not be a project package of this kind."
            )
        val scene = AmSceneParser.parse(xml)
        val mapper = Mapper(scene, sink, nowMs) { amUri, filename ->
            resolveStored(amUri, filename, storedMedia)
        }
        val project = mapper.map()
        if (fontNames.isNotEmpty()) {
            mapper.reportSkipped(
                "${fontNames.size} font file(s) inside the package " +
                    "(${fontNames.take(3).joinToString(", ")}${if (fontNames.size > 3) ", …" else ""}) " +
                    "were not installed — text uses the closest built-in font instead."
            )
        }
        if (otherEntries.isNotEmpty()) {
            mapper.reportSkipped(
                "${otherEntries.size} other file(s) in the package were not used " +
                    "(${otherEntries.take(3).joinToString(", ")}${if (otherEntries.size > 3) ", …" else ""})."
            )
        }
        return Result.Ok(project, mapper.report())
    }

    private fun importSceneXml(xml: ByteArray, sink: AmImportSink, nowMs: Long): Result {
        val scene = AmSceneParser.parse(xml)
        val mapper = Mapper(scene, sink, nowMs) { amUri, _ -> resolveExternal(amUri) }
        val project = mapper.map()
        return Result.Ok(project, mapper.report())
    }

    private fun drain(zip: ZipInputStream, totalCounter: LongArray) {
        val chunk = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = zip.read(chunk)
            if (n < 0) break
            total += n
            totalCounter[0] += n
            if (total > MAX_MEDIA_ENTRY_BYTES ||
                totalCounter[0] > MAX_TOTAL_MEDIA_BYTES
            ) throw TooLargeException()
        }
    }

    /** Basename only, safe characters only — entry names never become paths. */
    internal fun sanitisedBasename(entryName: String): String? {
        val base = entryName.replace('\\', '/').substringAfterLast('/').trim()
        if (base.isBlank() || base == "." || base == "..") return null
        val cleaned = base.map { ch ->
            if (ch.isLetterOrDigit() || ch in "._-") ch else '_'
        }.joinToString("")
        return cleaned.takeIf { it.isNotBlank() && !it.startsWith(".") }
    }

    private fun resolveStored(
        amUri: String?,
        filename: String?,
        storedMedia: Map<String, String>
    ): String? {
        val candidates = listOfNotNull(
            amUri?.let { sanitisedBasename(it.removePrefix("am-internal:///").removePrefix("am:")) },
            filename?.let { sanitisedBasename(it) }
        )
        for (candidate in candidates) {
            storedMedia[candidate.lowercase(Locale.US)]?.let { return it }
        }
        return resolveExternal(amUri)
    }

    private fun resolveExternal(amUri: String?): String? {
        if (amUri.isNullOrBlank()) return null
        // Device media references keep working on the phone they came
        // from; internal hash references only resolve inside a package.
        return if (amUri.startsWith("content://") || amUri.startsWith("file://")) amUri else null
    }

    // ------------------------------------------------------------------
    // Mapping
    // ------------------------------------------------------------------

    /**
     * Coordinate composition for a (possibly nested) scene: a point
     * in scene pixels becomes a normalised frame position via
     * `origin + M * px`, where M is a 2x2 matrix. The root scene is
     * origin 0, M = diag(1/width, 1/height); a flattened group
     * composes its placement, scale and rotation into M, so children
     * of a rotated group land rotated around the group centre.
     */
    private data class Compose(
        val originX: Float,
        val originY: Float,
        val m00: Float,
        val m01: Float,
        val m10: Float,
        val m11: Float,
        val rotationDeg: Float,
        val opacity: Float,
        val timeOffsetMs: Long,
        val timeScale: Double
    ) {
        /** Normalised length of one scene-pixel step along x / y. */
        val xAxisNorm: Float get() = sqrt(m00 * m00 + m10 * m10)
        val yAxisNorm: Float get() = sqrt(m01 * m01 + m11 * m11)
    }

    private class Mapper(
        private val scene: AmScene,
        private val sink: AmImportSink,
        private val nowMs: Long,
        private val resolveMedia: (amUri: String?, filename: String?) -> String?
    ) {
        private val imported = mutableListOf<String>()
        private val approximated = mutableListOf<String>()
        private val skipped = mutableListOf<String>()

        private val overlayClips = mutableListOf<MediaClip>()
        private val textOverlays = mutableListOf<TextOverlay>()
        private val audioTracks = mutableListOf<AudioTrack>()
        private var overlayLane = 0

        private val mediaByUri: MutableMap<String, AmMedia> =
            scene.media.associateBy { it.uri }.toMutableMap()

        fun reportImported(entry: String) { imported += entry }
        fun reportApproximated(entry: String) { approximated += entry }
        fun reportSkipped(entry: String) { skipped += entry }
        fun report(): ImportReport = ImportReport(imported, approximated, skipped)

        fun map(): Project {
            val totalMs = scene.totalTimeMs.coerceAtLeast(1L)
            val rootCompose = Compose(
                originX = 0f, originY = 0f,
                m00 = 1f / scene.width.toFloat(), m01 = 0f,
                m10 = 0f, m11 = 1f / scene.height.toFloat(),
                rotationDeg = 0f, opacity = 1f,
                timeOffsetMs = 0L, timeScale = 1.0
            )
            processLayers(scene.layers, rootCompose, depth = 0)

            // Background carrier: a full-frame picture of the scene
            // background colour on the main track. It gives text and
            // overlays a real base to sit on (and the project its
            // exact duration) even when the original was made only of
            // shapes and text.
            val bgArgb = scene.bgColorArgb?.takeIf { (it ushr 24) != 0L } ?: 0xFF000000L
            val bgUri = runCatching {
                sink.storeShapeImage(
                    AmShapeImageSpec(
                        kind = "rect",
                        fillArgb = bgArgb,
                        aspect = scene.width.toFloat() / scene.height.toFloat()
                    )
                )
            }.getOrNull()
            val clips = mutableListOf<MediaClip>()
            if (bgUri != null) {
                clips += MediaClip(
                    id = UUID.randomUUID().toString(),
                    name = "Background",
                    uri = bgUri,
                    durationMs = totalMs,
                    trimStartMs = 0L,
                    trimEndMs = totalMs,
                    trackIndex = 0,
                    type = ClipType.IMAGE,
                    timelineOffsetMs = 0L,
                    textOverlays = textOverlays.toList()
                )
                imported += "Background colour and project size " +
                    "(${scene.width}×${scene.height}, ${scene.fps} fps)"
            } else if (textOverlays.isNotEmpty()) {
                // No carrier could be made: keep the text on the first
                // overlay so it is not lost, and say so.
                val first = overlayClips.firstOrNull()
                if (first != null) {
                    overlayClips[0] = first.copy(textOverlays = textOverlays.toList())
                    approximated += "Text layers were attached to the first picture/video " +
                        "layer because a background could not be created."
                } else {
                    skipped += "${textOverlays.size} text layer(s) could not be kept " +
                        "because a background could not be created."
                }
            }
            clips += overlayClips

            if (overlayLane > 9) {
                approximated += "${overlayLane - 9} layer(s) share the top timeline " +
                    "lane with another layer (the editor has 9 overlay lanes), " +
                    "so they show and hide together with it."
            }
            val markers = scene.bookmarksMs.mapIndexed { index, t ->
                TimelineMarker(
                    id = UUID.randomUUID().toString(),
                    timeMs = t.coerceIn(0L, totalMs),
                    name = "Bookmark ${index + 1}"
                )
            }
            if (markers.isNotEmpty()) {
                imported += "${markers.size} bookmark(s) as timeline markers"
            }

            return Project(
                id = UUID.randomUUID().toString(),
                name = scene.title?.take(80)?.takeIf { it.isNotBlank() } ?: "Imported project",
                durationMs = totalMs,
                resolution = resolutionLabel(scene.width, scene.height),
                fps = scene.fps,
                clips = clips,
                audioTracks = audioTracks,
                markers = markers.sortedBy { it.timeMs },
                videoAspectRatio = scene.width.toFloat() / scene.height.toFloat(),
                lastEditedMs = nowMs,
                timingModelVersion = Project.CURRENT_TIMING_MODEL_VERSION
            )
        }

        private fun resolutionLabel(width: Int, height: Int): String {
            val shortSide = minOf(width, height)
            return when {
                shortSide >= 2160 -> "4K"
                shortSide >= 1080 -> "1080p"
                shortSide >= 720 -> "720p"
                else -> "480p"
            }
        }

        private fun processLayers(layers: List<AmLayer>, compose: Compose, depth: Int) {
            for (layer in layers) {
                if (layer.hidden) {
                    skipped += "Hidden layer '${layer.displayName}' was left out " +
                        "(it was switched off in the original)."
                    continue
                }
                if (layer.blending.equals("mask", ignoreCase = true)) {
                    skipped += "Mask layer '${layer.displayName}' was left out — " +
                        "masking another layer is not supported here yet."
                    continue
                }
                if (layer.parentId != null) {
                    approximated += "Layer '${layer.displayName}' followed another layer " +
                        "in the original; here it moves on its own."
                }
                if (layer.speedClamped) {
                    approximated += "Layer '${layer.displayName}' played faster or " +
                        "slower than this editor supports; its speed was brought " +
                        "to the closest supported speed."
                }
                if (layer.transform.hasPivot) {
                    approximated += "Layer '${layer.displayName}' rotated around a " +
                        "custom pivot point; here it rotates around its centre."
                }
                when (layer.kind) {
                    AmLayerKind.AUDIO -> mapAudio(layer, compose)
                    AmLayerKind.TEXT -> mapText(layer, compose)
                    AmLayerKind.EMBED -> mapEmbed(layer, compose, depth)
                    AmLayerKind.SHAPE -> mapShape(layer, compose)
                    AmLayerKind.UNKNOWN -> skipped +=
                        "Layer '${layer.displayName}' (${layer.unknownTag ?: "unknown type"}) " +
                        "is not a kind this importer understands yet."
                }
            }
        }

        private fun layerWindow(layer: AmLayer, compose: Compose): Pair<Long, Long> {
            val start = compose.timeOffsetMs + (layer.startMs * compose.timeScale).roundToLong()
            val end = compose.timeOffsetMs + (layer.endMs * compose.timeScale).roundToLong()
            return start.coerceAtLeast(0L) to end.coerceAtLeast(start + 1L)
        }

        private fun timeLabel(startMs: Long, endMs: Long): String =
            String.format(Locale.US, "%.1f–%.1fs", startMs / 1000.0, endMs / 1000.0)

        private fun mapEmbed(layer: AmLayer, compose: Compose, depth: Int) {
            val child = layer.childScene
            if (child == null || depth >= 4) {
                skipped += "Group '${layer.displayName}' was left out — " +
                    "its contents could not be read."
                return
            }
            val (startMs, endMs) = layerWindow(layer, compose)
            val base = sampleTransform(layer, 0.0, compose, defaultSizePx = null)
            if (layer.transform.isAnimated) {
                approximated += "Group '${layer.displayName}' itself was animated; " +
                    "its layers were placed at the group's starting position and " +
                    "keep their own animation."
            }
            for (effect in layer.effects) {
                skipped += "Effect '${effect.name}' on group '${layer.displayName}' " +
                    "was left out — effects on a whole group are not supported here yet."
            }
            val timeScale = if (child.totalTimeMs > 0) {
                (endMs - startMs).toDouble() / child.totalTimeMs.toDouble()
            } else 1.0
            // Child px -> parent px: rotate/scale around the child
            // centre, then place at the group location; then the
            // parent compose maps parent px to the frame.
            val rawLoc = layer.transform.location.valueAt(
                0.0, listOf(scene.width / 2f, scene.height / 2f, 0f)
            )
            val rawScale = layer.transform.scale.valueAt(0.0, listOf(1f, 1f))
            val rawRotation = layer.transform.rotation.valueAt(0.0, listOf(0f))
                .getOrElse(0) { 0f }
            val theta = Math.toRadians(rawRotation.toDouble())
            val cosT = cos(theta).toFloat()
            val sinT = sin(theta).toFloat()
            val sx = rawScale.getOrElse(0) { 1f }
            val sy = rawScale.getOrElse(1) { sx }
            // A = R * diag(sx, sy): child px offset -> parent px offset.
            val a00 = cosT * sx; val a01 = -sinT * sy
            val a10 = sinT * sx; val a11 = cosT * sy
            val childCx = child.width / 2f
            val childCy = child.height / 2f
            val parentPxAtChildOriginX =
                rawLoc.getOrElse(0) { 0f } - (a00 * childCx + a01 * childCy)
            val parentPxAtChildOriginY =
                rawLoc.getOrElse(1) { 0f } - (a10 * childCx + a11 * childCy)
            val childCompose = Compose(
                originX = compose.originX +
                    compose.m00 * parentPxAtChildOriginX +
                    compose.m01 * parentPxAtChildOriginY,
                originY = compose.originY +
                    compose.m10 * parentPxAtChildOriginX +
                    compose.m11 * parentPxAtChildOriginY,
                m00 = compose.m00 * a00 + compose.m01 * a10,
                m01 = compose.m00 * a01 + compose.m01 * a11,
                m10 = compose.m10 * a00 + compose.m11 * a10,
                m11 = compose.m10 * a01 + compose.m11 * a11,
                rotationDeg = compose.rotationDeg + rawRotation,
                opacity = compose.opacity * base.opacity,
                timeOffsetMs = startMs,
                timeScale = compose.timeScale * timeScale
            )
            imported += "Group '${layer.displayName}' opened up into its layers " +
                "(${timeLabel(startMs, endMs)})"
            // Group media declarations join the lookup for its layers.
            for (media in child.media) if (media.uri !in mediaByUri) mediaByUri[media.uri] = media
            processLayers(child.layers, childCompose, depth + 1)
        }

        private fun mapAudio(layer: AmLayer, compose: Compose) {
            val (startMs, endMs) = layerWindow(layer, compose)
            val media = layer.src?.let { mediaByUri[it] }
            val uri = resolveMedia(layer.src, media?.filename)
            if (uri == null) {
                skipped += "Audio layer '${layer.displayName}' was left out — " +
                    "its sound file (${media?.filename ?: "unknown file"}) is not " +
                    "inside this project file. Import the package version to keep it, " +
                    "or add the sound again in the editor."
                return
            }
            val trimStart = (layer.inTimeMs ?: 0L).coerceAtLeast(0L)
            val sourceDuration = media?.durationMs ?: layer.outTimeMs ?: (endMs - startMs)
            val trimEnd = (layer.outTimeMs ?: (trimStart + (endMs - startMs)))
                .coerceIn(trimStart + 1L, maxOf(sourceDuration, trimStart + 1L))
            audioTracks += AudioTrack(
                id = UUID.randomUUID().toString(),
                name = layer.displayName,
                uri = uri,
                volume = (layer.gain ?: 1f).coerceIn(0f, 1f),
                trimStartMs = trimStart,
                trimEndMs = trimEnd,
                startTimeMs = startMs,
                sourceDurationMs = sourceDuration,
                kind = AudioTrack.Kind.MUSIC
            )
            imported += "Audio layer '${layer.displayName}' (${timeLabel(startMs, endMs)})"
            reportEffects(layer, audioOnly = true)
        }

        private fun mapText(layer: AmLayer, compose: Compose) {
            val text = layer.text?.trim()
            if (text.isNullOrBlank()) {
                skipped += "An empty text layer was left out."
                return
            }
            val (startMs, endMs) = layerWindow(layer, compose)
            val base = sampleTransform(layer, 0.0, compose, defaultSizePx = null)
            val effectivePx = (layer.textSizePx ?: 48f) * abs(base.scaleY)
            val rawSizeScale = (effectivePx / scene.height.toFloat()) / 0.07f
            val sizeScale = rawSizeScale.coerceIn(0.3f, 4f)
            if (rawSizeScale != sizeScale) {
                approximated += "Text '${layer.displayName}' was very " +
                    (if (rawSizeScale > sizeScale) "large" else "small") +
                    "; its size was brought to the closest size supported here."
            }
            val (fontKey, fontNote) = mapFont(layer.font)
            if (fontNote != null) approximated += fontNote
            val keyframes = buildKeyframes(
                layer, compose, defaultSizePx = null,
                scaleMax = 4f, clampTranslate = false
            ) { sample, _ ->
                // Text keyframes are offsets from the base pose.
                KeyframeValues(
                    translateX = sample.centerX - base.centerX,
                    translateY = sample.centerY - base.centerY,
                    scale = if (abs(base.scaleY) > 0.001f) {
                        abs(sample.scaleY) / abs(base.scaleY)
                    } else 1f,
                    rotationDeg = sample.rotationDeg - base.rotationDeg,
                    opacity = if (base.opacity > 0.01f) {
                        (sample.opacity / base.opacity).coerceIn(0f, 1f)
                    } else sample.opacity
                )
            }
            textOverlays += TextOverlay(
                id = UUID.randomUUID().toString(),
                text = text,
                x = base.centerX,
                y = base.centerY,
                sizeScale = sizeScale,
                colorArgb = layer.fillColorArgb ?: 0xFFFFFFFFL,
                fontFamily = fontKey,
                isItalic = fontKeyItalic(layer.font),
                isBold = fontWeight(layer.font) >= 600,
                startMs = startMs,
                endMs = endMs,
                rotationDeg = base.rotationDeg,
                opacity = base.opacity.coerceIn(0f, 1f),
                textAlign = when (layer.textAlign?.lowercase(Locale.US)) {
                    "left" -> "LEFT"
                    "right" -> "RIGHT"
                    else -> "CENTER"
                },
                keyframes = keyframes
            )
            imported += "Text layer '${layer.displayName}' (${timeLabel(startMs, endMs)})" +
                if (keyframes.keyframes.isNotEmpty()) " with its animation" else ""
            reportEffects(layer, audioOnly = false)
        }

        private fun mapShape(layer: AmLayer, compose: Compose) {
            val mediaUri = layer.fillVideo ?: layer.fillImage ?: layer.src
            if (layer.fillType.equals("media", ignoreCase = true) || mediaUri != null) {
                mapMediaLayer(layer, compose, mediaUri)
                return
            }
            val kind = when (layer.shapeKind?.lowercase(Locale.US)) {
                ".rect", "rect" -> "rect"
                ".roundrect", "roundrect" -> "roundrect"
                ".circle", "circle", ".ellipse", "ellipse" -> "circle"
                ".triangle", "triangle" -> "triangle"
                ".line", "line" -> "line"
                else -> null
            }
            if (kind == null) {
                skipped += "Shape layer '${layer.displayName}' " +
                    "(${layer.shapeKind ?: "unknown shape"}) was left out — " +
                    "that shape is not supported here yet."
                return
            }
            if (layer.fillType.equals("none", ignoreCase = true) &&
                layer.fillColorArgb == null && layer.gradientStartArgb == null
            ) {
                skipped += "Shape layer '${layer.displayName}' had no fill colour " +
                    "and was left out."
                return
            }
            val baseSize = layer.size.valueAt(0.0, listOf(100f, 100f))
            val aspect = shapeAspect(layer, compose, baseSize)
            val cornerFraction = if (kind == "roundrect") {
                val radius = layer.cornerRadiusPx ?: (baseSize.getOrElse(1) { 100f } * 0.25f)
                (radius / (2f * baseSize.getOrElse(0) { 100f }.coerceAtLeast(1f)))
                    .coerceIn(0f, 0.5f)
            } else 0f
            val uri = runCatching {
                sink.storeShapeImage(
                    AmShapeImageSpec(
                        kind = kind,
                        fillArgb = layer.fillColorArgb ?: 0xFFFFFFFFL,
                        gradientStartArgb = layer.gradientStartArgb,
                        gradientEndArgb = layer.gradientEndArgb,
                        aspect = aspect,
                        cornerRadiusFraction = cornerFraction
                    )
                )
            }.getOrNull()
            if (uri == null) {
                skipped += "Shape layer '${layer.displayName}' could not be drawn " +
                    "and was left out."
                return
            }
            if (layer.hasBorder || layer.hasShadow) {
                approximated += "Shape '${layer.displayName}' had a border/shadow " +
                    "that was not carried over."
            }
            addOverlayClip(layer, compose, uri, isVideo = false, media = null)
            imported += "Shape layer '${layer.displayName}' as a picture " +
                "(${timeLabel(layerWindow(layer, compose).first, layerWindow(layer, compose).second)})"
        }

        private fun mapMediaLayer(layer: AmLayer, compose: Compose, mediaUri: String?) {
            val media = mediaUri?.let { mediaByUri[it] }
            val isVideo = layer.fillVideo != null ||
                media?.type?.startsWith("video") == true
            val uri = resolveMedia(mediaUri, media?.filename)
            val (startMs, endMs) = layerWindow(layer, compose)
            if (uri == null) {
                // Keep the layer's place, timing and animation as a
                // placeholder so the edit's structure survives; name
                // the missing file plainly.
                approximated += "${if (isVideo) "Video" else "Photo"} layer " +
                    "'${layer.displayName}' was kept as an empty placeholder — " +
                    "its file (${media?.filename ?: "unknown file"}) is not inside " +
                    "this project file. Import the package version to keep it, " +
                    "or replace it in the editor."
            }
            addOverlayClip(layer, compose, uri ?: "", isVideo, media)
            if (uri != null) {
                imported += "${if (isVideo) "Video" else "Photo"} layer " +
                    "'${layer.displayName}' (${timeLabel(startMs, endMs)})"
            }
        }

        private fun addOverlayClip(
            layer: AmLayer,
            compose: Compose,
            uri: String,
            isVideo: Boolean,
            media: AmMedia?
        ) {
            val (startMs, endMs) = layerWindow(layer, compose)
            val timelineDur = (endMs - startMs).coerceAtLeast(1L)
            val defaultSize = defaultSizePx(layer, media)
            val base = sampleTransform(layer, 0.0, compose, defaultSize)
            val aspect = shapeAspect(layer, compose, layer.size.valueAt(0.0, defaultSize))
            val keyframes = buildKeyframes(layer, compose, defaultSize) { sample, sizePx ->
                KeyframeValues(
                    translateX = sample.centerX,
                    translateY = sample.centerY,
                    scale = widthFraction(sample, sizePx, compose),
                    rotationDeg = sample.rotationDeg,
                    opacity = sample.opacity
                )
            }
            val trimStart = if (isVideo) (layer.inTimeMs ?: 0L).coerceAtLeast(0L) else 0L
            val sourceDuration = when {
                !isVideo -> timelineDur
                media?.durationMs != null -> media.durationMs
                layer.outTimeMs != null -> layer.outTimeMs
                else -> trimStart + (timelineDur * layer.speed).roundToLong()
            }
            val trimEnd = if (isVideo) {
                (trimStart + (timelineDur * layer.speed).roundToLong())
                    .coerceIn(trimStart + 1L, maxOf(sourceDuration, trimStart + 1L))
            } else timelineDur
            val blend = mapBlend(layer)
            val rawWidthFraction =
                widthFraction(base, layer.size.valueAt(0.0, defaultSize), compose)
            if (rawWidthFraction > OVERLAY_MAX_SCALE ||
                base.centerX !in 0f..1f || base.centerY !in 0f..1f
            ) {
                approximated += "Layer '${layer.displayName}' was larger than, or " +
                    "partly outside, the frame; it was brought to the closest " +
                    "size and position this editor shows in preview and export."
            }
            overlayLane += 1
            overlayClips += MediaClip(
                id = UUID.randomUUID().toString(),
                name = layer.displayName,
                uri = uri,
                durationMs = maxOf(sourceDuration, trimEnd),
                trimStartMs = trimStart,
                trimEndMs = trimEnd,
                trackIndex = overlayLane.coerceIn(1, 9),
                type = ClipType.OVERLAY,
                timelineOffsetMs = startMs,
                speedMultiplier = layer.speed,
                speedPoints = if (isVideo && abs(layer.speed - 1f) > 0.001f) {
                    listOf(SpeedPoint(0f, layer.speed), SpeedPoint(1f, layer.speed))
                } else emptyList(),
                keyframes = keyframes,
                pipX = base.centerX.coerceIn(0f, 1f),
                pipY = base.centerY.coerceIn(0f, 1f),
                pipScale = rawWidthFraction.coerceIn(0.05f, OVERLAY_MAX_SCALE),
                pipRotationDeg = base.rotationDeg,
                pipOpacity = base.opacity.coerceIn(0f, 1f),
                overlayAspect = aspect.coerceIn(0.05f, 20f),
                overlayBlend = blend,
                overlayFlipH = base.scaleX < 0f,
                overlayFlipV = base.scaleY < 0f,
                overlayVolume = if (isVideo) (layer.gain ?: 1f).coerceIn(0f, 2f) else 0f,
                gpuFilterConfig = mapEffects(layer)
            )
        }

        private fun defaultSizePx(layer: AmLayer, media: AmMedia?): List<Float> {
            // Shape size holds half-extents; a media layer without a
            // size covers the frame, a plain shape defaults to 100px.
            val w = media?.width?.toFloat()
            val h = media?.height?.toFloat()
            return if (w != null && h != null && w > 0f && h > 0f) {
                listOf(w / 2f, h / 2f)
            } else {
                listOf(scene.width / 2f, scene.height / 2f)
            }
        }

        private fun shapeAspect(layer: AmLayer, compose: Compose, sizePx: List<Float>): Float {
            val base = sampleTransform(layer, 0.0, compose, sizePx)
            val widthFrac = widthFraction(base, sizePx, compose)
            val heightNorm = 2f * sizePx.getOrElse(1) { 100f } * abs(base.scaleY) *
                compose.yAxisNorm
            if (heightNorm <= 0.0001f) return 1f
            return (widthFrac * scene.width) / (heightNorm * scene.height)
        }

        private fun widthFraction(sample: Sample, sizePx: List<Float>, compose: Compose): Float =
            2f * sizePx.getOrElse(0) { 100f } * abs(sample.scaleX) * compose.xAxisNorm

        private data class Sample(
            val centerX: Float,
            val centerY: Float,
            val scaleX: Float,
            val scaleY: Float,
            val rotationDeg: Float,
            val opacity: Float
        )

        private fun sampleTransform(
            layer: AmLayer,
            tNorm: Double,
            compose: Compose,
            defaultSizePx: List<Float>?
        ): Sample {
            val loc = layer.transform.location.valueAt(
                tNorm, listOf(scene.width / 2f, scene.height / 2f, 0f)
            )
            val scale = layer.transform.scale.valueAt(tNorm, listOf(1f, 1f))
            val rotation = layer.transform.rotation.valueAt(tNorm, listOf(0f))
            val opacity = layer.transform.opacity.valueAt(tNorm, listOf(1f))
            val locX = loc.getOrElse(0) { 0f }
            val locY = loc.getOrElse(1) { 0f }
            return Sample(
                centerX = compose.originX + compose.m00 * locX + compose.m01 * locY,
                centerY = compose.originY + compose.m10 * locX + compose.m11 * locY,
                scaleX = scale.getOrElse(0) { 1f },
                scaleY = scale.getOrElse(1) { scale.getOrElse(0) { 1f } },
                rotationDeg = normaliseRotation(
                    compose.rotationDeg + rotation.getOrElse(0) { 0f }
                ),
                opacity = (compose.opacity * opacity.getOrElse(0) { 1f }).coerceIn(0f, 1f)
            )
        }

        private fun normaliseRotation(deg: Float): Float {
            var d = deg % 360f
            if (d > 180f) d -= 360f
            if (d < -180f) d += 360f
            return d
        }

        private data class KeyframeValues(
            val translateX: Float,
            val translateY: Float,
            val scale: Float,
            val rotationDeg: Float,
            val opacity: Float
        )

        /**
         * Merge the layer's animated properties into Apex keyframes at
         * the union of their keyframe times (plus both ends), sampling
         * every property at each time so nothing drifts. The easing
         * stored on a keyframe describes the segment starting there,
         * so it is carried onto the NEXT Apex keyframe, whose curve
         * describes the segment ending at it.
         */
        private fun buildKeyframes(
            layer: AmLayer,
            compose: Compose,
            defaultSizePx: List<Float>?,
            scaleMax: Float = OVERLAY_MAX_SCALE,
            clampTranslate: Boolean = true,
            values: (Sample, List<Float>) -> KeyframeValues
        ): KeyframeTrack {
            val props = listOf(
                layer.transform.location, layer.transform.scale,
                layer.transform.rotation, layer.transform.opacity, layer.size
            )
            if (props.none { it.isAnimated }) return KeyframeTrack()
            val allTimes = sortedSetOf(0.0, 1.0)
            for (prop in props) for (kf in prop.keyframes) allTimes += kf.t
            // A crafted file can carry ~10k union times; thin to a
            // sane keyframe count and say so, instead of stalling
            // the import and bloating the saved project.
            val times: Set<Double> = if (allTimes.size > MAX_UNION_KEYFRAMES) {
                approximated += "Layer '${layer.displayName}' had a very dense " +
                    "animation (${allTimes.size} keyframe times); it was " +
                    "simplified to $MAX_UNION_KEYFRAMES keyframes."
                val list = allTimes.toList()
                val step = list.size.toDouble() / MAX_UNION_KEYFRAMES
                (0 until MAX_UNION_KEYFRAMES)
                    .map { list[(it * step).toInt()] }
                    .toSortedSet()
                    .apply { add(1.0) }
            } else allTimes
            val (startMs, endMs) = layerWindow(layer, compose)
            val duration = (endMs - startMs).coerceAtLeast(1L)
            val timeList = times.toList()

            var unsupportedEasing = false
            var mixedEasing = false
            var previousRotation: Float? = null
            val keyframes = mutableListOf<Keyframe>()
            for ((index, t) in timeList.withIndex()) {
                val sample = sampleTransform(layer, t, compose, defaultSizePx)
                val sizePx = layer.size.valueAt(
                    t, defaultSizePx ?: listOf(100f, 100f)
                )
                val v = values(sample, sizePx)
                var curve = KeyframeCurve.LINEAR
                var cp: DoubleArray? = null
                if (index > 0) {
                    val segmentStart = timeList[index - 1]
                    val easings = props.mapNotNull { it.easingForSegment(segmentStart) }
                        .distinct()
                    if (easings.size > 1) mixedEasing = true
                    val easing = easings.firstOrNull()
                    if (easing != null && !AmEasing.isSupported(easing)) {
                        unsupportedEasing = true
                    }
                    val mapped = mapEasing(easing)
                    curve = mapped.first
                    cp = mapped.second
                }
                // Unwrap rotation so a spin crossing +/-180 keeps
                // turning the short way instead of sweeping back.
                var rotation = v.rotationDeg
                previousRotation?.let { prev ->
                    while (rotation - prev > 180f) rotation -= 360f
                    while (rotation - prev < -180f) rotation += 360f
                }
                previousRotation = rotation
                keyframes += Keyframe(
                    id = UUID.randomUUID().toString(),
                    timeMs = startMs + (t * duration).roundToLong(),
                    translateX = if (clampTranslate) v.translateX.coerceIn(0f, 1f)
                        else v.translateX,
                    translateY = if (clampTranslate) v.translateY.coerceIn(0f, 1f)
                        else v.translateY,
                    scale = v.scale.coerceIn(0.01f, scaleMax),
                    rotationDeg = rotation,
                    opacity = v.opacity.coerceIn(0f, 1f),
                    curve = curve,
                    bezierCp1X = cp?.get(0)?.toFloat(),
                    bezierCp1Y = cp?.get(1)?.toFloat(),
                    bezierCp2X = cp?.get(2)?.toFloat(),
                    bezierCp2Y = cp?.get(3)?.toFloat()
                )
            }
            if (unsupportedEasing) {
                approximated += "Layer '${layer.displayName}' used an easing style " +
                    "(such as elastic or repeating) that was brought in as a " +
                    "smooth movement instead — the timing may feel slightly different."
            }
            if (mixedEasing) {
                approximated += "Layer '${layer.displayName}' eased its position, " +
                    "size and fade differently; one easing was kept for the whole movement."
            }
            return KeyframeTrack(keyframes)
        }

        private fun mapEasing(raw: String?): Pair<KeyframeCurve, DoubleArray?> {
            if (raw.isNullOrBlank()) return KeyframeCurve.LINEAR to null
            val body = raw.trim().removePrefix("local ").trim()
            val head = body.substringBefore(' ').lowercase(Locale.US)
            return when (head) {
                "cubicbezier" -> {
                    val cp = AmEasing.bezierPoints(raw)
                    if (cp != null) KeyframeCurve.BEZIER to cp
                    else KeyframeCurve.LINEAR to null
                }
                "easein" -> KeyframeCurve.EASE_IN to null
                "easeout" -> KeyframeCurve.EASE_OUT to null
                "easeinout" -> KeyframeCurve.EASE_IN_OUT to null
                "hold", "step" -> KeyframeCurve.HOLD to null
                "elastic" -> KeyframeCurve.ELASTIC to null
                else -> KeyframeCurve.LINEAR to null
            }
        }

        private fun mapBlend(layer: AmLayer): OverlayBlend =
            when (layer.blending?.lowercase(Locale.US)) {
                null, "", "normal" -> OverlayBlend.NORMAL
                "screen" -> OverlayBlend.SCREEN
                "multiply" -> OverlayBlend.MULTIPLY
                "overlay" -> OverlayBlend.OVERLAY
                "soft-overlay", "softlight", "soft-light" -> OverlayBlend.SOFT_LIGHT
                else -> {
                    approximated += "Layer '${layer.displayName}' used the " +
                        "'${layer.blending}' blend style, which was brought in as Normal."
                    OverlayBlend.NORMAL
                }
            }

        // ---------------- Effects ----------------

        private fun effectValue(effect: AmEffect, vararg names: String): Float? {
            for (name in names) {
                val prop = effect.properties[name] ?: continue
                val v = prop.valueAt(0.0, listOf(Float.NaN)).firstOrNull()
                if (v != null && v.isFinite()) {
                    if (prop.isAnimated) {
                        approximated += "Effect '${effect.name}' changed over time; " +
                            "its starting value was kept for the whole layer."
                    }
                    return v
                }
            }
            return null
        }

        /**
         * Map the effects that have a real equivalent in the per-clip
         * colour/effect config. Everything else is named in the
         * report as skipped — never silently dropped.
         */
        private fun mapEffects(layer: AmLayer): GpuFilterConfig {
            var config = GpuFilterConfig()
            for (effect in layer.effects) {
                config = when (effect.name.lowercase(Locale.US)) {
                    "exposure" -> {
                        val v = effectValue(effect, "exposure", "value") ?: 0f
                        config.copy(exposure = v.coerceIn(-2f, 2f))
                    }
                    "brightcont2", "brightcont", "brightnesscontrast" -> config.copy(
                        brightness = (effectValue(effect, "brightness") ?: 0f)
                            .coerceIn(-1f, 1f),
                        contrast = (1f + (effectValue(effect, "contrast") ?: 0f))
                            .coerceIn(0f, 2f)
                    )
                    "satvib", "saturationvibrance" -> config.copy(
                        saturation = (1f + (effectValue(effect, "saturation") ?: 0f))
                            .coerceIn(0f, 2f),
                        vibrance = (effectValue(effect, "vibrance") ?: 0f)
                            .coerceIn(-1f, 1f)
                    )
                    "hueshift", "hue" -> config.copy(
                        hue = (effectValue(effect, "hue", "shift", "angle") ?: 0f)
                            .coerceIn(-180f, 180f)
                    )
                    "vignette" -> config.copy(
                        vignette = (effectValue(effect, "amount", "strength", "value") ?: 0.5f)
                            .coerceIn(0f, 1f)
                    )
                    "gaussianblur", "boxblur3", "boxblur", "dblur", "blur" -> {
                        val radius = effectValue(effect, "radius", "amount", "strength") ?: 10f
                        approximated += "Blur on '${layer.displayName}' was matched " +
                            "approximately — check the strength in the editor."
                        config.copy(
                            stylisticEffect = StylisticEffectType.GAUSSIAN_BLUR,
                            stylisticIntensity = (radius / 50f).coerceIn(0.05f, 1f)
                        )
                    }
                    "sharpen" -> config.copy(
                        sharpness = (effectValue(effect, "amount", "strength", "value") ?: 0.5f)
                            .coerceIn(0f, 1f)
                    )
                    "invert" -> config.copy(
                        stylisticEffect = StylisticEffectType.INVERT,
                        stylisticIntensity = 1f
                    )
                    "colortemperature", "temperature" -> config.copy(
                        temperature = (effectValue(effect, "temperature", "value") ?: 5000f)
                            .coerceIn(2000f, 10000f)
                    )
                    "highlightshadow" -> config.copy(
                        highlights = (1f + (effectValue(effect, "highlights") ?: 0f))
                            .coerceIn(0f, 2f),
                        shadows = (effectValue(effect, "shadows") ?: 0f).coerceIn(-1f, 1f)
                    )
                    else -> {
                        skipped += "Effect '${effect.name}' on layer " +
                            "'${layer.displayName}' was left out — there is no " +
                            "matching effect here yet."
                        config
                    }
                }
            }
            return config
        }

        /** Effects on text/audio layers have no per-clip config to land in. */
        private fun reportEffects(layer: AmLayer, audioOnly: Boolean) {
            for (effect in layer.effects) {
                skipped += "Effect '${effect.name}' on ${if (audioOnly) "audio" else "text"} " +
                    "layer '${layer.displayName}' was left out — there is no " +
                    "matching effect here yet."
            }
        }

        // ---------------- Fonts ----------------

        private fun fontParams(font: String?): Map<String, String> {
            if (font.isNullOrBlank()) return emptyMap()
            val query = font.substringAfter('?', "")
            if (query.isBlank()) return mapOf("name" to font)
            return query.split('&').mapNotNull { pair ->
                val key = pair.substringBefore('=')
                val value = pair.substringAfter('=', "")
                if (key.isBlank()) null
                else key to runCatching {
                    java.net.URLDecoder.decode(value, "UTF-8")
                }.getOrDefault(value)
            }.toMap()
        }

        private fun fontWeight(font: String?): Int =
            fontParams(font)["weight"]?.toIntOrNull() ?: 400

        private fun fontKeyItalic(font: String?): Boolean =
            fontParams(font)["italic"] == "1" ||
                font?.contains("italic", ignoreCase = true) == true

        private fun mapFont(font: String?): Pair<String, String?> {
            val name = fontParams(font)["name"]?.trim()
                ?.removeSuffix(".ttf")?.removeSuffix(".otf")
            if (name.isNullOrBlank()) return "sans" to null
            val key = when (name.lowercase(Locale.US).replace(" ", "").replace("-", "")) {
                "poppins" -> "poppins"
                "montserrat" -> "montserrat"
                "bebasneue", "bebas" -> "bebas"
                "anton" -> "anton"
                "greatvibes" -> "script"
                "serif", "timesnewroman", "georgia" -> "serif"
                "monospace", "couriernew" -> "monospace"
                "cursive" -> "cursive"
                else -> null
            }
            return if (key != null) {
                key to null
            } else {
                "sans" to "Text used the font '$name', which is not built in here — " +
                    "the closest built-in font was used instead."
            }
        }
    }
}
