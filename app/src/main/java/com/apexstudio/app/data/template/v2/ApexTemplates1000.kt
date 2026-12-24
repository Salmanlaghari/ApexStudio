package com.apexstudio.app.data.template.v2

/**
 * V2 1000+ template library. Populated by `scripts/convert_templates.js` from
 * `packs/flow-packs/apex-templates-*.ts`. Empty until the converter runs so
 * the build stays green; the gallery falls back to the v1 catalog when empty.
 */
object ApexTemplates1000 {
    val ALL: List<TemplateV2> = emptyList()
    val count: Int get() = ALL.size
}
