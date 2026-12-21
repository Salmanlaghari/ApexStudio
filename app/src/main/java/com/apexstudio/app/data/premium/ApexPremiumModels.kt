package com.apexstudio.app.data.premium

import kotlinx.serialization.Serializable

/**
 * Models for the premium 10s / 15s / 30s template catalog (v4).
 *
 * Unlike the earlier local 4–7s catalog, every template here has an EXACT
 * target duration, an offline music track looped to that exact duration, a
 * distinct platform-style archetype, and at most 6 clip slots (so the
 * multi-input composition never grows enough inputs to stall the player).
 */
@Serializable
data class ApexPremiumCatalogFile(
    val version: Int = 4,
    val asset: String = "templates/apex_premium_v4.json",
    val count: Int = 0,
    val description: String = "",
    val templates: List<ApexPremiumTemplate> = emptyList()
)

@Serializable
data class ApexPremiumTemplate(
    val id: String,
    val name: String,
    val category: String,
    val platform: String,
    val styleId: String,
    /** Exactly 10_000L, 15_000L or 30_000L. */
    val durationMs: Long,
    val aspectRatio: String = "9:16",
    val beatMs: Long = 500L,
    val clipSlots: List<ApexPremiumClipSlot> = emptyList(),
    val musicTrack: ApexPremiumMusicTrack,
    val themeBackground: ApexPremiumBackdrop,
    val textStyle: ApexPremiumTextStyle
) {
    val slotDurationMs: Long get() = clipSlots.sumOf { it.durationMs }
    val slotCount: Int get() = clipSlots.size
}

@Serializable
data class ApexPremiumClipSlot(
    val durationMs: Long,
    val transition: String,
    val transitionDurationMs: Long = 400L,
    val effect: String,
    val effectIntensity: Float = 0.3f,
    val speed: Float = 1f,
    val filter: String,
    val filterIntensity: Float = 0.8f
)

/** `loopToDurationMs == template.durationMs` guarantees no silent tail / clock gap. */
@Serializable
data class ApexPremiumMusicTrack(
    val id: String,
    val source: String = "royalty",
    val title: String,
    val bpm: Int,
    val sourceDurationMs: Long,
    val loopToDurationMs: Long
)

/** WALLPAPER = SHA-verified JPG; GRADIENT/GRID/BOKEH = procedural opaque artwork. */
@Serializable
data class ApexPremiumBackdrop(
    val wallpaperAssetId: String,
    val assetPath: String,
    val sha256: String,
    val name: String = "",
    val mode: String = "GRADIENT",
    val fallbackStartArgb: Long,
    val fallbackEndArgb: Long,
    val inset: Float = 0.08f
)

@Serializable
data class ApexPremiumTextStyle(
    val fontFamily: String,
    val titleColorArgb: Long = 0xFFFFFFFFL,
    val subtitleColorArgb: Long = 0xFFFFFFFFL,
    val titleAnimation: String,
    val subtitleAnimation: String,
    val titleSizeScale: Float,
    val subtitleSizeScale: Float,
    val sampleTitle: String,
    val sampleSubtitle: String,
    val titleX: Float,
    val titleY: Float,
    val subtitleX: Float,
    val subtitleY: Float,
    val textAlign: String = "CENTER",
    val isBold: Boolean = true,
    val isItalic: Boolean = false,
    val letterSpacingEm: Float = 0f,
    val bgArgb: Long? = null
)

/** One of the 16 distinct platform looks. */
data class ApexPremiumStyle(
    val key: String,
    val label: String,
    val platform: String,
    val fontFamily: String,
    val titleAnimation: String,
    val fallbackStartArgb: Long,
    val fallbackEndArgb: Long,
    val backdropMode: String,
    val inset: Float,
    val transitions: List<String>,
    val effects: List<String>,
    val filters: List<String>,
    val titleX: Float,
    val titleY: Float,
    val subtitleX: Float,
    val subtitleY: Float,
    val titleSizeScale: Float,
    val subtitleSizeScale: Float,
    val textAlign: String,
    val letterSpacingEm: Float,
    val bpmMin: Int,
    val bpmMax: Int,
    val hooks: List<String>,
    val captions: List<String>
)

data class ApexPremiumLoadResult(
    val templates: List<ApexPremiumTemplate>,
    val skippedIds: List<String> = emptyList(),
    val errors: List<String> = emptyList()
) {
    val ok: Boolean get() = errors.isEmpty() && skippedIds.isEmpty()
    val size: Int get() = templates.size
}
