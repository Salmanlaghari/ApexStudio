# Flow packs received for integration

Received packs (count verified):

- grading-palettes.ts — 120 grading presets
- ae-laghari-pack.ts — 120 AE Laghari Pack presets
- apex-design-system.ts — design tokens (20 colour tokens; 21st missing in source)
- apex-transitions.ts — 110 transitions (77 new first, 33 classic last)
- apex-transition-ui.ts — recovered transition UI Dp lines (incomplete recovery flagged)
- apex-transition-demo.ts — 24 demo backgrounds, 12 demo pairs

Integration into the Android app (Colour/Grading UI, AE pack, design system, transitions) is tracked as separate PRs. Full wiring is not done in this commit.

Template batch status:
- Received apex-templates-01.ts .. 10.ts (10 files).
- Each file header declares 100 templates (b01_ .. b10_ prefixes, ids tpl_b0X_*).
- Total = 1000 templates by file headers and unique batch prefixes.
- No duplicate batch prefixes across the 10 files.
- Template gallery is already a 2-column portrait grid; New badge and replace-old logic are pending.
- apex-features.ts received: 40 features listed (5 per category x 8 categories). Feature builds are separate PRs.
