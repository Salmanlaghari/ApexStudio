// apex-template-gallery-ui.ts
// Extracted verbatim from muse.db agent.subagent_items
// agent_id='2c69b637-04fb-46bd-aaa1-1763cdcb8ddb'
// seq 603 ('TEMPLATE_GALLERY_UI' structure read: prompt + export line only),
// seq 593 ('Px:' lines), seq 599 ('Colour:' lines), seq 606 ('gradient:' lines).
// Gallery design name given in the extraction task: 'Obsidian Glass Studio'
// (the designName key/value line itself is NOT in these chunks, so it is
// recorded here in this comment only, not as an invented key).
//
// IMPORTANT — PARTIAL RECOVERY, nothing invented:
// The source seqs are filtered browser.observe views (only lines containing
// 'Px:', 'Colour:' or 'gradient:' survived), so only the lines below were
// recovered. Section names/order are from the extraction task:
// screen, header, searchBar, chipsBar (incl. chips list), grid, card,
// badges, overlays, loadingShimmer, emptyState.
//
// What IS recovered verbatim:
// - seq 593: the full Px metric groups for header, searchBar, chipsBar,
//   grid, card, the 4 badges, the 3 overlays, loadingShimmer, emptyState,
//   in source order (gallery segment is the first segment of that chunk,
//   before the png template lines and the later detail-screen UI lines,
//   which were excluded).
// - seq 606: card bottomScrimGradient and the 4 badge gradient lines
//   (gallery segment after the badge interface line, before the png lines;
//   button/design-system gradients and the later detail-screen
//   fillGradient/gradient lines were excluded).
//
// What is NOT in these chunks (gaps, not invented):
// - seq 599 ('Colour:') contains NO identifiable gallery lines at all:
//   every non-template line in it belongs to the design-system/button UI,
//   so all gallery colours (screen background, header title/subtitle,
//   search background/border/placeholder/icon, chip selected/unselected
//   background/text/border, card background/border/title/meta, badge text,
//   overlay backgrounds/icons, shimmer base/highlight, empty-state and
//   reset-button colours) are missing. The gallery colour keys apparently
//   do not contain 'Colour:'.
// - screen section: no recovered lines at all (empty below, flagged).
// - chips list: the 25 chip labels (All, Trending, Latest, Top, New +
//   20 categories, per the seq 603 prompt) are not in these chunks.
// - grid column count (prompt says 2 columns; the code key/value line is
//   not recovered), card aspect ratio / image height, font weights,
//   all label/text/icon-name/opacity lines, badge labels.
// - Badge sub-key order: trending/latest/top/new follows the order named
//   in the seq 603 prompt; the badge key lines themselves were filtered
//   out, so this assignment is by prompt order + gradient sequence only.
// - Overlay sub-key names were filtered out; the 3 overlay groups are kept
//   verbatim in source order under a flagged recoveredGroups array instead
//   of invented keys. By metrics/position they correspond to the prompt's
//   play icon overlay (sizePx 42), slot count chip (bottom-left) and
//   favourite heart (top-right).
// - The badge interface field lines and one ambiguous gradient line are
//   kept verbatim in TEMPLATE_GALLERY_UI_RECOVERED_LINES at the bottom.

export const TEMPLATE_GALLERY_UI = {
  screen: {
    // GAP: no screen lines recovered from seqs 593/599/606 (background
    // colour etc. not present in these chunks).
  },
  header: {
    heightPx: 64,
    paddingHorizontalPx: 16,
    borderBottomWidthPx: 1,
    titleFontSizePx: 24,
    titleLetterSpacingPx: -0.5,
    subtitleFontSizePx: 12,
  },
  searchBar: {
    heightPx: 46,
    borderRadiusPx: 14,
    marginHorizontalPx: 16,
    marginTopPx: 10,
    marginBottomPx: 12,
    borderWidthPx: 1,
    inputFontSizePx: 14,
    iconSizePx: 18,
  },
  chipsBar: {
    heightPx: 36,
    borderRadiusPx: 999,
    paddingHorizontalPx: 14,
    gapPx: 8,
    containerPaddingHorizontalPx: 16,
    containerMarginBottomPx: 14,
    fontSizePx: 13,
    borderWidthPx: 1,
    // GAP: chips list (25 labels) not recovered from these chunks.
  },
  grid: {
    columnGapPx: 12,
    rowGapPx: 16,
    paddingHorizontalPx: 16,
    paddingBottomPx: 28,
  },
  card: {
    borderRadiusPx: 18,
    borderWidthPx: 1,
    footerPaddingHorizontalPx: 10,
    footerPaddingTopPx: 8,
    footerPaddingBottomPx: 10,
    titleFontSizePx: 14,
    metaRowGapPx: 10,
    metaMarginTopPx: 4,
    durationTextSizePx: 11,
    durationIconSizePx: 12,
    usesTextSizePx: 11,
    usesIconSizePx: 12,
    bottomScrimGradient: ['rgba(7, 8, 13, 0)', 'rgba(7, 8, 13, 0.88)'],
  },
  badges: {
    // Badge names/order per seq 603 prompt (trending/latest/top/new);
    // gradients in seq 606 source order. Badge labels/text colour missing.
    trending: {
      gradient: ['#FF3D68', '#FF8A00'],
      heightPx: 22,
      borderRadiusPx: 7,
      paddingHorizontalPx: 8,
      fontSizePx: 10,
      letterSpacingPx: 0.6,
      position: { topPx: 10, leftPx: 10 },
      shadowRadiusPx: 8,
    },
    latest: {
      gradient: ['#00F0FF', '#2563EB'],
      heightPx: 22,
      borderRadiusPx: 7,
      paddingHorizontalPx: 8,
      fontSizePx: 10,
      letterSpacingPx: 0.6,
      position: { topPx: 10, leftPx: 10 },
      shadowRadiusPx: 8,
    },
    top: {
      gradient: ['#FFD700', '#F59E0B'],
      heightPx: 22,
      borderRadiusPx: 7,
      paddingHorizontalPx: 8,
      fontSizePx: 10,
      letterSpacingPx: 0.6,
      position: { topPx: 10, leftPx: 10 },
      shadowRadiusPx: 8,
    },
    new: {
      gradient: ['#10B981', '#06B6D4'],
      heightPx: 22,
      borderRadiusPx: 7,
      paddingHorizontalPx: 8,
      fontSizePx: 10,
      letterSpacingPx: 0.6,
      position: { topPx: 10, leftPx: 10 },
      shadowRadiusPx: 8,
    },
  },
  overlays: {
    // GAP: overlay sub-key names not recovered; groups verbatim, in
    // seq 593 source order (play icon overlay / slot count chip /
    // favourite heart per the seq 603 prompt).
    recoveredGroups: [
      {
        sizePx: 42,
        iconSizePx: 18,
        borderWidthPx: 1,
        borderRadiusPx: 999,
      },
      {
        heightPx: 22,
        borderRadiusPx: 7,
        paddingHorizontalPx: 7,
        borderWidthPx: 1,
        fontSizePx: 10,
        position: { bottomPx: 10, leftPx: 10 },
      },
      {
        sizePx: 32,
        borderRadiusPx: 999,
        borderWidthPx: 1,
        iconSizePx: 16,
        position: { topPx: 10, rightPx: 10 },
      },
    ],
  },
  loadingShimmer: {
    cardBorderRadiusPx: 18,
    chipBorderRadiusPx: 999,
    // GAP: shimmer colours not recovered (no gallery lines in seq 599).
  },
  emptyState: {
    iconSizePx: 48,
    titleFontSizePx: 18,
    subtitleFontSizePx: 13,
    resetButtonHeightPx: 40,
    resetButtonBorderRadiusPx: 12,
  },
};

// ---------------------------------------------------------------------------
// Recovered lines that could not be assigned without inventing structure.
// Verbatim, in source order.
// ---------------------------------------------------------------------------
export const TEMPLATE_GALLERY_UI_RECOVERED_LINES = [
  // seq 603: prompt line + export line (structure read only):
  // export const TEMPLATE_GALLERY_UI = {
  //
  // seq 593 + seq 606: badge interface field lines (interface name and any
  // non-Px/gradient fields were filtered out, so no interface is declared):
  '  heightPx: number;',
  '  borderRadiusPx: number;',
  '  paddingHorizontalPx: number;',
  '  fontSizePx: number;',
  '  letterSpacingPx: number;',
  '    topPx: number;',
  '    leftPx: number;',
  '  shadowRadiusPx: number;',
  '  gradient: [string, string];',
  // seq 606: ambiguous gradient line immediately before the badge
  // interface line; parent section cannot be determined from these chunks
  // (may belong to the preceding design-system UI or to chipsBar selected
  // state), so it is preserved here unassigned, not placed in the object:
  "      gradient: ['#FF2A5F', '#FF6B35'],",
];
