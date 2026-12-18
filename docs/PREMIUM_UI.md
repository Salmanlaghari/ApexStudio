# Premium UI integration (design language only)

## Scope

The editor uses the real editor components and real callbacks. This document
describes the design language applied to that real chrome.

- Aurora gradient glass panels (linear/horizontal aurora brushes, glass fill,
  1dp hairline border, premium radii: 18/20/24dp).
- Compact header: 52dp total (`EditorLayoutMetrics.TopBarHeight`), with a
  premium glass panel and an inner row of 44dp, 8dp outer horizontal margin,
  4dp vertical margin.
- Fit/Cover/Fullscreen view-mode box beside Export: 28dp tall glass capsule,
  9sp bold `Fit` / `Cover` segments with gradient active fill, plus a
  fullscreen icon segment.
- Export: aurora gradient capsule, 36dp tall, min width 80dp, icon + text.

## No fake UI

- No preview canvas, no timeline, no dock/clip tool data and no Compare mode are
  shipped as fake widgets.
- Compare is intentionally absent: no real state exists for it.
- Fullscreen is an action, not a view mode.

## Existing behavior preserved

Existing public signatures, semantics, content descriptions, test tags, visible
texts, heights and callback behavior are unchanged.

- Top bar remains 52dp via `EditorLayoutMetrics.TopBarHeight`.
- Playback bar remains 52dp.
- Save status label/colors/retry behavior preserved (`Saved`,
  `Save failed · Retry`, retry invokes `onRetrySave`).
- Resolution dropdown keeps `Preview: Fit`, `Preview: Cover`, divider, and
  `720P`/`1080P`/`1440P`/`4K`.
- Export remains a real action with its enabled state.

## View-mode box behavior

The box always invokes the tapped segment's callback. The caller decides whether
to dispatch state changes:

- Tapping the active Fit segment when already Fit does not toggle Cover.
- Tapping Cover when already Cover does not toggle Fit.
- The fullscreen segment always invokes `onFullscreenToggle`.

Below 380dp width the box is omitted; Fit/Cover remains in the resolution
dropdown and fullscreen remains in the transport.

## Tests

- `EditorChromeTest` verifies the header identity semantics, long-click back,
  build identity dialog, save retry, and the resolution/preview actions.
- `PremiumViewModeBoxTest` verifies fit/cover guard behavior and the
  fullscreen action.

## Also integrated

- Transport (`PlaybackControlBar`): premium glass panel with aurora border,
  aurora timecode capsule border, aurora play button with dark icon. All real
  callbacks unchanged (play/pause, undo/redo, clip boundaries, frame step,
  keyframe, fullscreen) and real timecode from player position/duration.
- Preview tool rails (`LeftToolRail`/`RightToolRail`): premium glass panels;
  every item keeps its real panel callback.
- Editor root background: aurora glow brush over the real editor; preview
  surface, timeline and dock remain the real components.

## Not integrated from the pack (and why)

- `PremiumEditorScreen`/`PremiumEditorBody` shell: Canvas-painted fake preview
  scene and fake timeline tracks/clips/waveform — shipping that would be fake
  UI, so it was not used. The real `EditorPreviewArea`/player and real
  timeline stay in place.
- Compare view mode: no real compare state exists in the editor.
- Transition inspector text panel and dock/clip tool enums: static shell data
  with no real wiring.
- `docs/premium_mockup.html`: design reference only, not added to the repo.

## Verification status

CI + Kilo review on the PR; device-unverified until Prince tests on his phone.
