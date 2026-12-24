// apex-transition-ui.ts
// Extracted verbatim from muse.db agent.subagent_items
// agent_id='8cea2cf6-3a5a-43aa-8744-e142be57dc5e'
// function_call_output seqs 291,292,293,298,299,300,305,306,307,317,318
// seqs 322,323 also checked (strpos = 0 for APEX_TRANSITION_UI, pickerSheet,
// categoryTabs, durationControl, timelineJunctionMarker, sheetHeight,
// gridColumns) — they contain no transition-UI lines.
//
// IMPORTANT — INCOMPLETE RECOVERY, nothing invented:
// The source seqs are filtered browser.observe views, so only the lines
// below survived. The full APEX_TRANSITION_UI object body, its section
// boundaries and most non-Dp lines (colours, labels, gridColumns,
// sheetHeightDp key, pickerSheet key, preview-card and apply-button keys,
// duration slider range values, easing options, interfaces for the UI
// object) are NOT present in these seqs and are marked missing at the
// bottom. Dp lines from seq 318 are kept verbatim, in source order,
// deduped; their parent section keys were stripped by the source filter,
// so they are stored as recovered lines, not assigned to invented sections.

// ---------------------------------------------------------------------------
// Verbatim recovered fragments (in seq order)
// ---------------------------------------------------------------------------
// seq 291:
// export interface ApexTransition {          <-- CUT, fields not present
// seq 298:
// export const APEX_TRANSITION_UI = {       <-- CUT, body not in this seq
// seq 299:
//     heightDp: 320,
// Sheet Height: 320 dp (min 260 dp, max 440 dp)
// seq 300:
// Yeh raha LATEST TRANSITIONS — BATCH 2: TRANSITION UI DESIGN (apex-transition-ui.ts), jismein Transition Picker Sheet, Category Tabs, Live Preview Card (with NEW badge), Duration/Easing controls, Timeline Junction Marker, aur Apply/Apply-to-All buttons ke mukammal design tokens aur layout specs hain.
//   timelineJunctionMarker: {               <-- CUT, body not in this seq
// Junction Button Size: 24 × 24 dp, radius 6 dp
// seq 306:
//   categoryTabs: {                         <-- CUT, body not in this seq
// seq 307:
//   durationControl: {                      <-- CUT, body not in this seq
// seq 317:
//         infiniteTransition.animateFloat(  <-- CUT, arguments not present
// seq 292, 293, 305: no text content in the filtered view.
//
// seq 318 (Dp-filtered view) transition-UI tail, verbatim and in order,
// deduped (identical lines kept once, first occurrence):
export const APEX_TRANSITION_UI_RECOVERED_DP_LINES = [
  '    heightDp: 320,',
  '    minHeightDp: 260,',
  '    maxHeightDp: 440,',
  '    topRadiusDp: 24,',
  '    handleWidthDp: 38,',
  '    handleHeightDp: 4,',
  '    paddingHorizontalDp: 16,',
  '    paddingTopDp: 10,',
  '    paddingBottomDp: 16,',
  '    heightDp: 44,',
  '    searchIconSizeDp: 20,',
  '    closeIconSizeDp: 22,',
  '      heightDp: 30,',
  '      paddingHorizontalDp: 12,',
  '      radiusDp: 999,',
  '    heightDp: 36,',
  '    gapDp: 8,',
  '    paddingVerticalDp: 4,',
  '    pillRadiusDp: 999,',
  '    gapDp: 10,',
  '    cardWidthDp: 78,',
  '    cardHeightDp: 96,',
  '    previewSizeDp: 64,',
  '    previewRadiusDp: 12,',
  '    selectedBorderWidthDp: 2,',
  '    unselectedBorderWidthDp: 1,',
  '      radiusDp: 4,',
  '      paddingHorizontalDp: 5,',
  '      paddingVerticalDp: 2,',
  '      topOffsetDp: 4,',
  '      rightOffsetDp: 4,',
  '    heightDp: 48,',
  '    trackHeightDp: 4,',
  '    thumbSizeDp: 18,',
  '    widthDp: 24,',
  '    heightDp: 24,',
  '    radiusDp: 6,',
  '    iconSizeDp: 14,',
  '    heightDp: 52,',
  '    gapDp: 12,',
  '      heightDp: 42,',
  '      radiusDp: 12,',
] as const;

// Recovered section openers only — bodies were cut in the source views.
// Do not treat these empty objects as the design; see missing list below.
export const APEX_TRANSITION_UI_RECOVERED_SECTIONS = [
  'APEX_TRANSITION_UI',
  'timelineJunctionMarker',
  'categoryTabs',
  'durationControl',
] as const;

// ---------------------------------------------------------------------------
// MISSING / CUT (plainly, not invented):
// - Full APEX_TRANSITION_UI object: section keys/boundaries for the Dp
//   lines above (pickerSheet key itself never appears; sheetHeightDp and
//   gridColumns keys/values never appear in seqs 291-323 checked).
// - categoryTabs body (tab labels, colours, selected/unselected values
//   beyond the Dp lines above).
// - durationControl body (slider min/max/step/default, easing options
//   beyond heightDp: 48 / trackHeightDp: 4 / thumbSizeDp: 18 above).
// - Live Preview Card section key and non-Dp values (card 78x96,
//   preview 64, radius 12, border 2/1 and badge offsets above are the
//   only recovered values; NEW badge text/colour not recovered).
// - timelineJunctionMarker body beyond widthDp: 24, heightDp: 24,
//   radiusDp: 6, iconSizeDp: 14 and the summary line
//   "Junction Button Size: 24 × 24 dp, radius 6 dp".
// - Apply / Apply-to-All button keys, labels and colours beyond
//   heightDp: 52, gapDp: 12 and the deduped nested
//   heightDp: 42 / radiusDp: 12 pair (that pair appeared twice in
//   seq 318, presumably once per button; deduped to one per instruction).
// - interface ApexTransition fields (seq 291 opener only) and any
//   transition-UI interface. The interface Dp fields in seq 318
//   (heightDp: number; etc.) belong to the design-system button
//   interface already saved in apex-design-system.ts, not repeated here.
// - infiniteTransition.animateFloat( arguments/body (seq 317).
// ---------------------------------------------------------------------------
