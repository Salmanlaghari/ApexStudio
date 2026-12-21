package com.apexstudio.app.data.template

import kotlinx.serialization.Serializable

/**
 * Typed shape of the premium 512-template catalog (data/premium).
 *
 * Every string id in here is a REAL id from the app: a bundled LUT
 * (filter manifest), an FxPreset, a PackedTransitionGlEffect builtin
 * transition, a FreeRoyaltyMusic track, or a SHA-pinned wallpaper from
 * backgrounds/wallpapers.json. [ApexTemplateCatalog] refuses to load a
 * template whose ids do not resolve, so a bad recipe can never reach a
 * preview surface (and can never show as a black frame).
 *
 * No JSON mirror asset is shipped: the typed Kotlin catalog is the only
 * authority (the pack's ~872KB JSON duplicate was dropped on purpose).
 */
@Serializable
data class ApexTemplateCatalogFile(
    val version: Int = 3,
    val count: Int = 0,
    val description: String = "",
    val templates: List<ApexTemplate> = emptyList()
)

@Serializable
data class ApexTemplate(
    val id: String,
    val name: String,
    val category: String,
    val aspectRatio: String = "16:9",
    val beatMs: Long = 500L,
    val clipSlots: List<ApexClipSlot> = emptyList(),
    val musicTrack: ApexMusicTrack,
    val themeBackground: ApexThemeBackground,
    val textStyle: ApexTextStyle
) {
    val totalDurationMs: Long get() = clipSlots.sumOf { it.durationMs }
    val slotCount: Int get() = clipSlots.size

    /** Project frame aspect (width / height) for this template. */
    val aspectFloat: Float get() = if (aspectRatio == "9:16") 9f / 16f else 16f / 9f
}

/** One timeline slot: exact output duration, transition, FX, speed and LUT. */
@Serializable
data class ApexClipSlot(
    val durationMs: Long,
    val transition: String,
    val transitionDurationMs: Long = 500L,
    val effect: String,
    val effectIntensity: Float = 0.3f,
    val speed: Float = 1f,
    val filter: String,
    val filterIntensity: Float = 0.8f
)

/** `source = "royalty"` means an offline synthesized WAV from FreeRoyaltyMusic. */
@Serializable
data class ApexMusicTrack(
    val id: String,
    val source: String = "royalty",
    val title: String,
    val bpm: Int,
    val durationMs: Long
)

/**
 * Background image BEHIND the video. The real JPG comes from the installed
 * SHA-verified wallpaper pack; if the pack is not installed, a deterministic
 * opaque aurora gradient in these two colours is generated instead. Neither
 * path is black, and gallery preview, editor preview and export all use the
 * same [ApexThemeBackground] (see ApexTemplateProjectFactory.backdropFileFor).
 */
@Serializable
data class ApexThemeBackground(
    val wallpaperAssetId: String,
    val assetPath: String,
    val sha256: String,
    val name: String = "",
    val fallbackStartArgb: Long,
    val fallbackEndArgb: Long,
    val inset: Float = 0.06f,
    /** WALLPAPER / GRADIENT / GRID / BOKEH backdrop artwork mode. */
    val mode: String = "GRADIENT"
)

@Serializable
data class ApexTextStyle(
    val fontFamily: String = "sans",
    val titleColorArgb: Long = 0xFFFFFFFFL,
    val subtitleColorArgb: Long = 0xFFFFFFFFL,
    val titleAnimation: String = "FADE_IN",
    val subtitleAnimation: String = "SLIDE_UP",
    val titleSizeScale: Float = 1.28f,
    val subtitleSizeScale: Float = 0.72f,
    val sampleTitle: String,
    val sampleSubtitle: String,
    val textAlign: String = "CENTER",
    val isBold: Boolean = true,
    val isItalic: Boolean = false,
    val letterSpacingEm: Float = 0f,
    val bgArgb: Long? = null,
    val titleX: Float = 0.5f,
    val titleY: Float = 0.10f,
    val subtitleX: Float = 0.5f,
    val subtitleY: Float = 0.92f
)

/** Load outcome is explicit: skipped ids are reported, never silently dropped. */
data class ApexTemplateLoadResult(
    val templates: List<ApexTemplate>,
    val skippedIds: List<String> = emptyList(),
    val errors: List<String> = emptyList()
) {
    val ok: Boolean get() = errors.isEmpty() && skippedIds.isEmpty()
    val size: Int get() = templates.size
}
