# Template Conversion (v2 1000+)

Source `.ts` files live in `packs/flow-packs/apex-templates-NN.ts` (10 files, ~100 templates each).
The converter `scripts/convert_templates.js` reads them and emits
`app/src/main/java/com/apexstudio/app/data/template/v2/ApexTemplates1000.kt`
plus `ApexTemplates1000Part01.kt` .. `ApexTemplates1000PartNN.kt` (100 templates each,
to stay under the JVM 64KB method limit).

## Workflow

1. Place all 10 `apex-templates-NN.ts` files in `packs/flow-packs/`.
2. Run `node scripts/convert_templates.js`.
3. Verify: total `TemplateV2(` count across `ApexTemplates1000Part*.kt` should report 1000,
   and the script prints duplicate count (must be 0).
4. Extend `ApexTemplateProjectFactory` to handle the v2 slot shape (effect/filter/animation/transition/text/music) for real Apply.

## Status

- Files 01-05 received and read in full; structure confirmed: 100 templates each,
  20 categories x 5, badges trending/latest/top/new/none, 0 duplicates within.
- Files 06-10 pending.
- Converter and v2 model committed; `ApexTemplates1000.ALL` is empty until the
  converter runs against the on-disk `.ts` sources.
- Note: the `.ts` sources are chat attachments; they must be saved to
  `packs/flow-packs/` before the converter can run (not transcribed by hand).