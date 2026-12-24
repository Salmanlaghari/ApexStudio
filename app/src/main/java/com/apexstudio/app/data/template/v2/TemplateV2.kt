package com.apexstudio.app.data.template.v2

/**
 * Typed shape of the v2 1000+ template library (`apex-templates-01.ts` ..
 * `apex-templates-10.ts`). Mirrors the source `.ts` arrays verbatim so that
 * the converter in `scripts/convert_templates.js` can emit this file without
 * inventing values.
 *
 * Apply wiring lives in [com.apexstudio.app.data.template.ApexTemplateProjectFactory]
 * (extended for the v2 slot shape: effect/filter/animation/transition/text/music).
 */
data class TemplateV2Slot(
    val sec: Int,
    val media: String,
    val effect: String,
    val filter: String,
    val animation: String,
    val transition: String,
    val text: String,
    val textStyle: String
)

data class TemplateV2Music(
    val type: String,
    val bpm: Int,
    val mood: String
)

data class TemplateV2Cover(
    val imageUrl: String,
    val description: String
)

data class TemplateV2(
    val id: String,
    val name: String,
    val category: String,
    val badge: String,
    val aspectRatio: String,
    val durationSec: Int,
    val slotCount: Int,
    val slots: List<TemplateV2Slot>,
    val music: TemplateV2Music,
    val cover: TemplateV2Cover,
    val uses: Int
)

/**
 * V2 1000+ template library. Populated by `scripts/convert_templates.js` from
 * `packs/flow-packs/apex-templates-*.ts`. Empty until the converter runs so
 * the build stays green; the gallery falls back to the v1 catalog when empty.
 */
object ApexTemplates1000 {
    val ALL: List<TemplateV2> = emptyList()
    val count: Int get() = ALL.size
}