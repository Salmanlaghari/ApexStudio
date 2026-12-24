# Transition Picker UI — Recovered Values (incomplete)

Source: `apex-transition-ui.ts`. The source was a filtered browser view, so only a
subset of lines survived. Nothing below is invented; missing items are listed
plainly.

## Recovered (verbatim Dp lines)

See `app/src/main/java/com/apexstudio/app/data/transitionui/TransitionUiRecovered.kt`
for the 42 recovered lines in source order, deduped. Summary of recovered values:

- Sheet: heightDp 320 (min 260, max 440), topRadiusDp 24, handleWidthDp 38,
  handleHeightDp 4, paddingHorizontalDp 16, paddingTopDp 10, paddingBottomDp 16.
- Header/search: heightDp 44, searchIconSizeDp 20, closeIconSizeDp 22.
- Category tabs: heightDp 30, paddingHorizontalDp 12, radiusDp 999.
- Card grid: heightDp 36, gapDp 8, paddingVerticalDp 4, pillRadiusDp 999,
  gapDp 10, cardWidthDp 78, cardHeightDp 96, previewSizeDp 64, previewRadiusDp 12,
  selectedBorderWidthDp 2, unselectedBorderWidthDp 1, badge radiusDp 4,
  paddingHorizontalDp 5, paddingVerticalDp 2, topOffsetDp 4, rightOffsetDp 4.
- Duration control: heightDp 48, trackHeightDp 4, thumbSizeDp 18.
- Junction button: widthDp 24, heightDp 24, radiusDp 6, iconSizeDp 14.
- Apply buttons: heightDp 52, gapDp 12, and a deduped nested pair
  heightDp 42 / radiusDp 12 (appeared twice in source, once per button).

## Missing / cut (not invented)

- Full `APEX_TRANSITION_UI` object: section keys/boundaries for the Dp lines above.
  The `pickerSheet` key itself never appears; `sheetHeightDp` and `gridColumns`
  keys/values never appear in seqs 291-323.
- `categoryTabs` body: tab labels, colours, selected/unselected values beyond
  the Dp lines above.
- `durationControl` body: slider min/max/step/default, easing options beyond
  heightDp 48 / trackHeightDp 4 / thumbSizeDp 18.
- Live Preview Card section key and non-Dp values (card 78x96, preview 64,
  radius 12, border 2/1 and badge offsets above are the only recovered values;
  NEW badge text/colour not recovered).
- `timelineJunctionMarker` body beyond widthDp 24, heightDp 24, radiusDp 6,
  iconSizeDp 14 and the summary line "Junction Button Size: 24 x 24 dp,
  radius 6 dp".
- Apply / Apply-to-All button keys, labels and colours beyond heightDp 52,
  gapDp 12 and the deduped nested heightDp 42 / radiusDp 12 pair.
- `ApexTransition` interface fields (seq 291 opener only) and any transition-UI
  interface.
- `infiniteTransition.animateFloat` arguments/body (seq 317).

## Recovered section openers only (bodies cut)

- `APEX_TRANSITION_UI`
- `timelineJunctionMarker`
- `categoryTabs`
- `durationControl`

## Demo preview spec (from apex-transition-demo.ts)

- animateOnly: `isSelected || isVisibleActive`
- progress: 0 -> 1 over `durationMs` (loop)
- static thumbnail progress: 0.5
- textureA: `u_texA = imageA`, textureB: `u_texB = imageB`
- blackFrameAtJunction: false
- 24 demo backgrounds, 12 demo pairs (see TransitionDemoData.kt).

## Design rule applied

Only values present in the recovered source are stored. Missing values are left
unset rather than invented. The existing TransitionPickerSheet already provides
categories grid, live demo thumbnails, duration slider, Apply/Apply-to-All and
junction marker; the recovered Dp values above are the available spec for them.