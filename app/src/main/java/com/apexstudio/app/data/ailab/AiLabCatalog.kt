package com.apexstudio.app.data.ailab

import com.apexstudio.app.ai.AiAvailability
import com.apexstudio.app.ai.AiFeatureAvailability
import com.apexstudio.app.ai.AiFeatureDescription
import com.apexstudio.app.ai.AiFeatureId
import com.apexstudio.app.ai.AiFeatureRegistry

/**
 * Tier A — "surface what already ships", with ZERO new models/deps/network.
 *
 * This is a pure, JVM-testable capability map over the repo's existing
 * [AiFeatureRegistry] inventory (21 features) and its pinned model lock
 * (13 files). It does NOT create a backend, does NOT download anything, and
 * does NOT claim model bytes equal a working editor feature: the registry's
 * honest [AiAvailability] stays the single source of truth for status.
 *
 * Important build fact (app/build.gradle.kts `stageRuntimeAssets`): release
 * builds bundle only 3 model weights of the 13 pinned files by default —
 * selfie_segmenter.tflite, super-resolution-10.onnx and
 * mediapipe-face-landmarker.task (plus the small alignment config JSONs).
 * The other weights arrive through the existing
 * user-driven "Optional AI models" dialog or `-PincludeBundledAiModels=true`.
 * So "offline" here means: once the file is present, inference never needs
 * the network. It never means "every model is inside every APK".
 */
object AiLabCatalog {

    /** Capability families shown as sections in the AI Lab screen. */
    val GROUPS: List<String> = listOf(
        "Smart editing", "Subtitles", "Face & pose", "Background", "Enhance", "Safety"
    )

    /** Real editor destinations. Null = informational only, no action button. */
    enum class Route(val workspace: String) {
        LOCAL_ANALYSIS("ai"),
        CAPTIONS("captions"),
        VIDEO_UPSCALE("hd-enhance"),
        BACKGROUND_REPLACE("bg-removal")
    }

    /** Kept in sync with `aiToolActionForId` in AiToolsPanel.kt by the JVM test. */
    val ROUTES: Map<AiFeatureId, Route> = mapOf(
        AiFeatureId.SMART_TRIM to Route.LOCAL_ANALYSIS,
        AiFeatureId.SCENE_ANALYSIS to Route.LOCAL_ANALYSIS,
        AiFeatureId.STYLE_ANALYSIS to Route.LOCAL_ANALYSIS,
        AiFeatureId.AUTO_CROP to Route.LOCAL_ANALYSIS,
        AiFeatureId.FACE_TRACKING to Route.LOCAL_ANALYSIS,
        AiFeatureId.FACE_AWARE_REFRAME to Route.LOCAL_ANALYSIS,
        AiFeatureId.ONNX_UPSCALING to Route.VIDEO_UPSCALE,
        AiFeatureId.SUBTITLES to Route.CAPTIONS,
        AiFeatureId.WORD_TIMED_SUBTITLES to Route.CAPTIONS,
        AiFeatureId.BACKGROUND_REPLACE to Route.BACKGROUND_REPLACE
    )

    /** The 13 integrity-pinned files from assets/models/models.lock.json. */
    val PINNED_MODEL_PATHS: List<String> = listOf(
        "mediapipe/mediapipe-face-landmarker.task",
        "mediapipe/mediapipe-pose-landmarker.task",
        "mediapipe/mediapipe-hand-landmarker.task",
        "mediapipe/selfie_segmenter.tflite",
        "whisper/tiny-encoder.int8.onnx",
        "whisper/tiny-decoder.int8.onnx",
        "whisper/tiny-tokens.txt",
        "alignment/wav2vec2-base-960h-int8.onnx",
        "alignment/vocab.json",
        "alignment/preprocessor_config.json",
        "alignment/config.json",
        "super_resolution/super-resolution-10.onnx",
        "background_removal/modnet_photographic.onnx"
    )

    /**
     * Debug/evaluation-only: app/src/debug/assets/models/style_transfer/candy-9.onnx.
     * It is excluded from release builds and is NOT in models.lock.json's 13 pins;
     * AiFeatureRegistry reports it ENGINE_UNAVAILABLE with a license/provenance
     * caveat. Tier A must show it as unavailable, never as a ready feature.
     */
    val DEBUG_ONLY_MODEL_PATHS: List<String> = listOf("style_transfer/candy-9.onnx")

    /** Model weights bundled in default release builds; other weights are optional packs. */
    val BUNDLED_BY_DEFAULT: Set<String> = setOf(
        "mediapipe/selfie_segmenter.tflite",
        "super_resolution/super-resolution-10.onnx",
        "mediapipe/mediapipe-face-landmarker.task"
    )

    private val GROUP_OF: Map<AiFeatureId, String> = mapOf(
        AiFeatureId.SMART_TRIM to "Smart editing",
        AiFeatureId.SCENE_ANALYSIS to "Smart editing",
        AiFeatureId.STYLE_ANALYSIS to "Smart editing",
        AiFeatureId.AUTO_CROP to "Smart editing",
        AiFeatureId.SUBTITLES to "Subtitles",
        AiFeatureId.WORD_TIMED_SUBTITLES to "Subtitles",
        AiFeatureId.FACE_AWARE_REFRAME to "Face & pose",
        AiFeatureId.FACE_BLUR to "Face & pose",
        AiFeatureId.FACE_TRACKING to "Face & pose",
        AiFeatureId.POSE_EFFECTS to "Face & pose",
        AiFeatureId.SKELETON_OVERLAY to "Face & pose",
        AiFeatureId.GESTURE_CONTROL to "Face & pose",
        AiFeatureId.MEDIAPIPE_FACE to "Face & pose",
        AiFeatureId.MEDIAPIPE_POSE to "Face & pose",
        AiFeatureId.MEDIAPIPE_HAND to "Face & pose",
        AiFeatureId.BACKGROUND_BLUR to "Background",
        AiFeatureId.BACKGROUND_REPLACE to "Background",
        AiFeatureId.ONNX_BACKGROUND_REMOVAL to "Background",
        AiFeatureId.ONNX_UPSCALING to "Enhance",
        AiFeatureId.ONNX_STYLE_TRANSFER to "Enhance",
        AiFeatureId.CONTENT_MODERATION to "Safety"
    )

    /** Model file names required by a feature, from the REAL registry (no invented ids). */
    fun modelFilesOf(id: AiFeatureId): List<String> =
        AiFeatureRegistry.knownRequirements[id].orEmpty()
            .map { it.fileName }
            .filter { it.isNotBlank() }

    fun bundledByDefault(id: AiFeatureId): Boolean =
        modelFilesOf(id).any { file ->
            PINNED_MODEL_PATHS.any { path -> path.endsWith("/$file") && path in BUNDLED_BY_DEFAULT }
        }

    fun groupOf(id: AiFeatureId): String = GROUP_OF[id] ?: "Unknown"

    /** Neutral status text; never says "working" for a non-READY backend. */
    fun statusOf(availability: AiAvailability): String = when (availability) {
        AiAvailability.READY -> "Available"
        AiAvailability.MODEL_REQUIRED -> "Optional model needed"
        AiAvailability.MODEL_MISSING -> "Model not installed"
        AiAvailability.ENGINE_UNAVAILABLE -> "Not available yet"
    }

    val HONESTY_NOTICE =
        "Availability only checks local files. It is not permission to run a protected AI action, and model bytes do not prove preview/export quality."

    data class Capability(
        val id: AiFeatureId,
        val title: String,
        val summary: String,
        val group: String,
        val status: String,
        /** The registry's own message — shown verbatim, never rewritten. */
        val detail: String,
        val modelFiles: List<String>,
        val bundledByDefault: Boolean,
        val route: Route?,
        val offline: Boolean = true,
        val needsNetwork: Boolean = false
    )

    /** Pure: inventory in, display model out. No Context, no IO, no inference. */
    fun capabilities(inventory: List<AiFeatureAvailability>): List<Capability> =
        inventory.map { f ->
            val description = AiFeatureRegistry.descriptions[f.id]
                ?: AiFeatureDescription("Unknown", "No description available for this feature.")
            Capability(
                id = f.id,
                title = description.title,
                summary = description.summary,
                group = groupOf(f.id),
                status = statusOf(f.availability),
                detail = f.message,
                modelFiles = modelFilesOf(f.id),
                bundledByDefault = bundledByDefault(f.id),
                route = ROUTES[f.id]
            )
        }

    fun summary(inventory: List<AiFeatureAvailability>): String {
        val ready = inventory.count { it.isReady }
        val withRoute = inventory.count { ROUTES.containsKey(it.id) }
        return "$ready/${inventory.size} local backends ready · $withRoute editor actions · ${PINNED_MODEL_PATHS.size} integrity-pinned files · 0 network calls"
    }

    /** Hard invariant for this entire tier. */
    fun violatesNoNetworkRule(items: List<Capability>): Boolean =
        items.any { !it.offline || it.needsNetwork }
}
