package com.apexstudio.app.data.templatecard

/**
 * Typed shape of one PNG card design spec from `apex-template-card-images.ts`.
 *
 * Mirrors the source `.ts` array verbatim so the converter in
 * `scripts/convert_template_cards.js` can emit this file without inventing values.
 */
data class TemplateCardBackground(
    val type: String,
    val description: String,
    val colours: List<String>
)

data class TemplateCardOverlay(
    val gradient: String,
    val opacity: Double
)

data class TemplateCardHeadline(
    val text: String,
    val font: String,
    val sizePx: Int,
    val weight: String,
    val colour: String,
    val position: String,
    val safeMarginPx: Int
)

data class TemplateCardSubtext(
    val text: String,
    val sizePx: Int,
    val colour: String
)

data class TemplateCardDecor(
    val elements: List<String>,
    val colours: List<String>
)

data class TemplateCardImage(
    val id: String,
    val category: String,
    val name: String,
    val fileName: String,
    val widthPx: Int,
    val heightPx: Int,
    val aspectRatio: String,
    val imageUrl: String,
    val background: TemplateCardBackground,
    val overlay: TemplateCardOverlay,
    val headline: TemplateCardHeadline,
    val subtext: TemplateCardSubtext,
    val decor: TemplateCardDecor,
    val resultLook: String
)

/**
 * V2 template card image pool (100 PNG card specs). Populated by
 * `scripts/convert_template_cards.js` from `packs/flow-packs/apex-template-card-images.ts`.
 * Empty until the converter runs.
 */
object TemplateCardImages {
    val ALL: List<TemplateCardImage> = emptyList()
    val count: Int get() = ALL.size
}