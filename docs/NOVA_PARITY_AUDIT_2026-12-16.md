# Nova-Parity design doc — repo audit (16 Dec 2026)

Design doc: `ApexStudio_NovaParity_Premium_Timeline_Design` v1.0 (731 lines).
Audited against main `bd39c08c`. The doc's proposed parallel `timeline/`
package was **not** created: the editor already has a mature timeline
under different names, and a second model would be a fake/parallel system
that preview/export would not use. Gaps were implemented into the
existing system instead.

## Resolved paths (doc §15)

| Doc name | Actual repo path |
|---|---|
| `MegaPreset` | `data/megapack/MegaPreset.kt` (data class) + `MegaPack.presets` |
| `FilterManifest` | `data/filter/FilterManifest.kt` |
| `GlEffect` chain | Media3 `GlEffect` via `data/filter/BeautyGlEffect.kt`, `data/effect/*GlEffect.kt` |
| `ExportEngine` | `data/export/ExportEngine.kt`, `ProjectCompositionExport.kt` |
| `BeautyGlEffect` | `data/filter/BeautyGlEffect.kt` |
| `EspcnSuperResolutionAdapter` | `ai/onnx/EspcnSuperResolutionAdapter.kt` |
| Timeline model | `domain/model/timeline/` (TimelineModels, KeyframeInterpolator, TimelineKeyframeEditing, ProjectTimelineAdapter) |
| Timeline UI | `ui/components/VideoTimeline.kt` + `ui/screens/editor/EditorTimelineUi.kt` |
| Keyframe curves | `domain/model/Models.kt` `KeyframeCurve` (linear/ease/hold/spring/overshoot/bounce/elastic/bezier with draggable handles in `KeyframePanel.kt`) |

## Already present (verified in code, not doc claims)

- Centre-fixed playhead with tracks scrolling under it, playhead-anchored
  pinch zoom, magnetic snap (clip edges + shared timecodes + markers +
  beat), snap guide line, haptics, edge auto-scroll.
- Keyframe diamond on the clip; property sub-lanes only when the user
  opens them (`keyframeSubLanesOpen`, default closed).
- Mute/Cover in a left gutter, not over layers; text edge-drag extends
  duration, centre tap edits; layers fully visible with push reorder.
- Beat markers + snap-to-beat; speed curves; blend modes; masks
  (shape/chroma/luma/segmentation); motion tracking; effect stack panel
  with per-effect toggle/params; presets + community (separate tabs,
  search, favourites); layouts; autosave (30 s, user-configurable);
  undo/redo; `.apexproj` import/export with strict manifest validation;
  `.apexpreset` v1; delete-account; no `READ_PHONE_STATE`.
- Transitions: 123 bundled (189 params) on this main. The 131-transition
  pack (254 total) is a separate lane (PR #506) and was not touched here.

## Doc claims that were wrong or stale

- "Assumed" paths mostly exist; the doc's new `timeline/` model would
  duplicate `domain/model/timeline/` + `VideoTimeline`.
- Asset packs are **not** all bundled in assets: stickers/text/mega packs
  are on-demand downloads, so `assets/luts 592 .cube` etc. is not the
  shipped layout.
- User-facing names still said "Lakha" in places (Laghari Pack filters,
  community seeds, template) and a few text presets carried other
  brands' names. Fixed in this round (display names only; internal ids
  unchanged so saved projects keep working).

## Implemented in this round

1. Subtitle files: SRT / WebVTT / ASS import + export
   (`data/captions/SubtitleFile.kt`), wired into
   Editor → Text → Auto captions → "Subtitle file". Imported cues use
   the same caption track as generated captions, so preview, export,
   caption styles and clear all apply; import is undoable.
2. Project store backup/recovery: the previous valid project blob is
   kept (`projects_json_backup`); a corrupt primary falls back to it
   on load and on mutation instead of returning an empty list or
   refusing every save. Both corrupt still refuses to overwrite.
3. Laghari display-name rename + brand-free text preset / import labels.
4. Permission + display-name audit tests.

## Honest remaining (not built, not faked)

- GIF / image-sequence / audio-only export formats; frame-range export.
- Urdu/Sindhi localisation (UI strings are hardcoded English today).
- Asset boards / endless library feed; theme derived from a LUT palette.
- Tracking-data JSON export; node-graph branching/merging. A linear
  node graph over the real per-clip chain (Clip -> effect/colour nodes
  -> mask node -> Output, same list and order as "Effects on this
  clip", preview = export) was built after this audit; branching
  compositing is still not built and is not claimed.
- 240 fps / 10-bit HDR export claims — current export options are the
  honest ceiling; no fake labels were added.
- Everything above is device-unverified until tested on a phone;
  merged/green CI is not proof of working.
