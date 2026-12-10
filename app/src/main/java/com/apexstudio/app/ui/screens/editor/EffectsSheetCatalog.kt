package com.apexstudio.app.ui.screens.editor

import com.apexstudio.app.data.fx.FxPreset
import com.apexstudio.app.data.megapack.MegaCategory
import com.apexstudio.app.data.megapack.MegaPack
import com.apexstudio.app.data.megapack.MegaPreset
import com.apexstudio.app.data.photoedit.PhotoFxRenderer
import com.apexstudio.app.domain.model.BodyEffectMode

/**
 * Wiring model for the grouped Effects sheet: the four groups and
 * where every entry goes. Pure data (no Compose) so unit tests can
 * pin that every entry resolves to a real destination — a tile
 * that opens nothing cannot be added without a test failing.
 */
enum class EffectsGroup(val label: String) {
    VIDEO("Video effects"),
    BODY("Body effects"),
    PHOTO("Photo effects"),
    SMART("Smart effects")
}

/** Real destinations a Smart-group entry can open. */
enum class SmartEffectDestination {
    BACKGROUND_REMOVAL,
    AUTO_CAPTIONS,
    HD_ENHANCE,
    BEAUTY
}

data class SmartEffectEntry(
    val id: String,
    val label: String,
    val description: String,
    val destination: SmartEffectDestination
)

data class BodyEffectEntry(
    val mode: BodyEffectMode,
    val label: String,
    val description: String
)

object EffectsSheetCatalog {

    val groups: List<EffectsGroup> = EffectsGroup.values().toList()

    /** Every video FX preset, in panel order (categories ride along). */
    val videoEffects: List<FxPreset> get() = FxPreset.values().toList()

    /** Mega Pack one-tap effect combos shown in the Video group. */
    val megaEffectCombos: List<MegaPreset>
        get() = MegaPack.presets.filter { it.category == MegaCategory.EFFECTS }

    val bodyEffects: List<BodyEffectEntry> = listOf(
        BodyEffectEntry(
            BodyEffectMode.OUTLINE_GLOW, "Outline Glow",
            "Coloured halo tracing your silhouette"
        ),
        BodyEffectEntry(
            BodyEffectMode.BG_BLUR, "Background Blur",
            "You stay sharp, the room goes soft"
        ),
        BodyEffectEntry(
            BodyEffectMode.BG_COLOUR, "Colour Background",
            "Replace the background with a solid colour"
        ),
        BodyEffectEntry(
            BodyEffectMode.BG_GRADIENT, "Gradient Background",
            "Replace the background with a colour gradient"
        ),
        BodyEffectEntry(
            BodyEffectMode.CLONE_ECHO, "Clone Echo",
            "Tinted echoes of you on both sides"
        )
    )

    /** Still-photo effects: the curated set with a real CPU renderer. */
    val photoEffects: List<FxPreset>
        get() = PhotoFxRenderer.SUPPORTED_IDS.mapNotNull { FxPreset.byId(it) }

    /**
     * Smart group: deterministic on-device tools only, honestly
     * named. Each entry opens its real existing flow; nothing here
     * is generative and nothing is a placeholder.
     */
    val smartEffects: List<SmartEffectEntry> = listOf(
        SmartEffectEntry(
            "smart_bg_removal", "Background Removal",
            "Cut yourself out with the person matte",
            SmartEffectDestination.BACKGROUND_REMOVAL
        ),
        SmartEffectEntry(
            "smart_auto_captions", "Auto Captions",
            "On-device speech-to-text captions",
            SmartEffectDestination.AUTO_CAPTIONS
        ),
        SmartEffectEntry(
            "smart_hd_enhance", "HD Enhance",
            "Clean HD look + ESPCN upscale on export",
            SmartEffectDestination.HD_ENHANCE
        ),
        SmartEffectEntry(
            "smart_beauty", "Beauty",
            "Skin smoothing, whitening, eye sharpening",
            SmartEffectDestination.BEAUTY
        )
    )

    /** Swatch colours offered for glow / backdrop / echo tint. */
    val bodyColours: List<Long> = listOf(
        0xFF00E5FFL, 0xFFFF4081L, 0xFFFFD740L, 0xFF69F0AEL,
        0xFFB388FFL, 0xFFFF6E40L, 0xFFFFFFFFL, 0xFF10131AL
    )
}
