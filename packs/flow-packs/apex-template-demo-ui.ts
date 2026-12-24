// ApexStudio TEMPLATE_DEMO_UI — recovered verbatim from extraction record
// agent.subagent_items agent_id='2c69b637-04fb-46bd-aaa1-1763cdcb8ddb':
//   seq=593 ('Px:' lines), seq=599 ('Colour:' lines), seq=606 ('gradient:' lines),
//   seq=603 (structure references — contained TEMPLATE_GALLERY_UI only, no demo structure).
//
// RECOVERY NOTES / GAPS (nothing below was invented):
// - The demo Px lines are the contiguous block in seq=593 after the PNG card
//   list (after the "Dimensions: Sabhi 540x960 ..." line), in original order.
//   Section assignment (screen/topBar/previewStage/progressBar/templateInfo/
//   musicRow/slotsStrip/applyButton) follows that order, the original
//   indentation, and the section list supplied with the task.
// - Original nested-object key names (e.g. the round buttons inside topBar)
//   do NOT appear in any chunk, because those header lines contain no
//   'Px:'/'Colour:'/'gradient:' text. They are therefore named
//   nested1/nested2/... here, in original order. Rename when the original
//   structure is available; all values inside them are verbatim.
// - seq=599 contains NO demo colour lines: its 'Colour:' lines belong to
//   earlier designs, and after the PNG card list there are no further
//   'Colour:' lines at all. Demo colours (screen/topBar/preview/info/music/
//   slots/apply backgrounds, text and border colours) are therefore MISSING
//   from this file — the original colour keys evidently did not contain the
//   substring 'Colour:'.
// - seq=606 contains exactly two demo gradient lines after the PNG card
//   list, in this order: fillGradient, then gradient. They are placed in
//   progressBar and applyButton respectively, matching section order.
// - No behaviour lines are present in any chunk (no 'behaviour', 'autoPlay',
//   'preview', 'slot' or 'apply' text in seq 593/599/606). The behaviour
//   spec supplied with the task — auto-play + loop, tap preview to
//   pause/play, tap a slot to jump, Apply opens the editor — is recorded
//   here as a comment only; no verbatim behaviour object could be recovered.
// - Any other non-Px/non-gradient demo lines (font weights, opacity,
//   aspect ratio, strings) likewise do not appear in the chunks and are
//   missing, not reconstructed.

export const TEMPLATE_DEMO_UI = {
  screen: {
    safeAreaTopPx: 44,
    safeAreaBottomPx: 34,
    safeAreaHorizontalPx: 16,
  },
  topBar: {
    heightPx: 56,
    paddingHorizontalPx: 16,
    nested1: {
      sizePx: 40,
      borderRadiusPx: 999,
      borderWidthPx: 1,
      iconSizePx: 20,
    },
    rightActionsGapPx: 10,
    nested2: {
      sizePx: 40,
      borderRadiusPx: 999,
      borderWidthPx: 1,
      iconSizePx: 18,
    },
    nested3: {
      sizePx: 40,
      borderRadiusPx: 999,
      borderWidthPx: 1,
      iconSizePx: 18,
    },
  },
  previewStage: {
    borderRadiusPx: 22,
    marginHorizontalPx: 16,
    marginTopPx: 4,
    marginBottomPx: 12,
    borderWidthPx: 1,
    nested1: {
      sizePx: 64,
      borderRadiusPx: 999,
      borderWidthPx: 1.5,
      iconSizePx: 26,
    },
  },
  progressBar: {
    heightPx: 4,
    borderRadiusPx: 999,
    marginHorizontalPx: 16,
    marginBottomPx: 12,
    thumbSizePx: 10,
    fillGradient: ['#00F0FF', '#8B5CF6'],
  },
  templateInfo: {
    paddingHorizontalPx: 16,
    marginBottomPx: 10,
    titleFontSizePx: 22,
    titleLetterSpacingPx: -0.3,
    metaRowGapPx: 12,
    metaMarginTopPx: 6,
    nested1: {
      heightPx: 24,
      borderRadiusPx: 8,
      paddingHorizontalPx: 10,
      borderWidthPx: 1,
      fontSizePx: 11,
    },
    durationTextSizePx: 13,
    durationIconSizePx: 14,
    usesTextSizePx: 13,
    usesIconSizePx: 14,
  },
  musicRow: {
    heightPx: 46,
    borderRadiusPx: 14,
    marginHorizontalPx: 16,
    marginBottomPx: 12,
    paddingHorizontalPx: 12,
    borderWidthPx: 1,
    iconSizePx: 16,
    titleFontSizePx: 13,
    typeBadgeFontSizePx: 11,
    nested1: {
      sizePx: 32,
      borderRadiusPx: 999,
      iconSizePx: 16,
    },
  },
  slotsStrip: {
    heightPx: 82,
    paddingHorizontalPx: 16,
    marginBottomPx: 14,
    gapPx: 10,
    thumbnailWidthPx: 54,
    thumbnailHeightPx: 76,
    thumbnailBorderRadiusPx: 12,
    unselectedBorderWidthPx: 1,
    selectedBorderWidthPx: 2,
    nested1: {
      sizePx: 18,
      borderRadiusPx: 6,
      fontSizePx: 10,
      position: { topPx: 4, leftPx: 4 },
    },
    nested2: {
      heightPx: 16,
      borderRadiusPx: 5,
      paddingHorizontalPx: 4,
      fontSizePx: 9,
      position: { bottomPx: 4, rightPx: 4 },
    },
  },
  applyButton: {
    heightPx: 54,
    borderRadiusPx: 16,
    marginHorizontalPx: 16,
    marginBottomPx: 8,
    textSizePx: 16,
    iconSizePx: 18,
    shadowRadiusPx: 14,
    gradient: ['#00F0FF', '#2563EB'],
  },
  // behaviour: NOT PRESENT in the extraction chunks — see header notes.
} as const;
