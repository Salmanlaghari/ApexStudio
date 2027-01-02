package com.apexstudio.app.ui.screens.editor

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import com.apexstudio.app.data.captions.WhisperCaptionEngine
import com.apexstudio.app.data.captions.CaptionStyles
import com.apexstudio.app.data.captions.CaptionTranslationPlanner
import com.apexstudio.app.presentation.viewmodel.CaptionTranslatePhase
import com.apexstudio.app.presentation.viewmodel.CaptionTranslateUiState
import com.apexstudio.app.data.captions.CaptionFillerDetector
import com.apexstudio.app.data.packs.download.PackManager
import com.apexstudio.app.ui.screens.settings.SettingsPreferences
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlin.math.roundToInt
import com.apexstudio.app.data.text.TextFontRegistry
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.text.TextAnimEngine
import com.apexstudio.app.data.text.TextAnimationAssist
import com.apexstudio.app.data.text.TextPreset
import com.apexstudio.app.data.text.TextPresetEngine
import com.apexstudio.app.data.text.TextDesignMotionPack
import com.apexstudio.app.data.text.TextDesignMotionPreset
import com.apexstudio.app.data.text.TextStyleGallery
import com.apexstudio.app.data.text.ApexMegaTextStudio
import com.apexstudio.app.data.text.MegaTextPreset
import com.apexstudio.app.data.text.MegaTextSection
import com.apexstudio.app.data.text.CapCutTextMotionPreset
import com.apexstudio.app.data.text.CapCutTextMotionStudio
import com.apexstudio.app.data.text.TextPackKind
import com.apexstudio.app.data.text.TextTemplateCatalog
import com.apexstudio.app.data.text.TextTemplateItem
import com.apexstudio.app.data.banner.BannerTemplate
import com.apexstudio.app.data.banner.BannerTemplates
import com.apexstudio.app.data.text.TextStyleMath
import com.apexstudio.app.data.text.TextStylePreset
import androidx.compose.ui.graphics.drawscope.Stroke
import com.apexstudio.app.domain.model.TextOverlay
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import com.apexstudio.app.ui.theme.ApexThemeTokens
import com.apexstudio.app.presentation.viewmodel.CaptionPhase
import com.apexstudio.app.presentation.viewmodel.CaptionUiState
import com.apexstudio.app.presentation.viewmodel.CaptionFillerReviewState
import kotlinx.coroutines.launch
import java.util.Locale

enum class TextPanelTab {
    /** Template preset grid with category chips. */
    PRESETS,
    /** Bundled open-licence font browser (previews the user's words). */
    EDIT,
    /** Colour / stroke / shadow / glow / background-pill controls. */
    STYLES,
    /** Deterministic text FX: style gallery + design/motion combos. */
    EFFECTS,
    /** Intro/outro/loop animations, mask, and movement controls. */
    ANIMATION,
    /** Speech/thought bubble templates. */
    BUBBLES,
    /** Saved text looks (starter set + the user's own). */
    SAVED_PRESETS,
    CAPTIONS,
    /** On-demand Text Pack: Text Badges / 3D Fonts / 3D Stickers PNG layers. */
    PACK
}

data class TextAnimationOption(
    val id: String,
    val label: String,
    val desc: String
)

val TEXT_ANIMATIONS = listOf(
    TextAnimationOption("NONE", "None", "Static subtitle"),
    TextAnimationOption("FADE_IN", "Fade In", "Smooth opacity dissolve"),
    TextAnimationOption("SLIDE_UP", "Slide Up", "Rises from below with fade"),
    TextAnimationOption("TYPEWRITER", "Typewriter", "Letter by letter reveal"),
    TextAnimationOption("POP_SPRING", "Pop Spring", "Springy overshoot zoom-in"),
    TextAnimationOption("BLUR_IN", "Blur In", "Sharpens out of a blur"),
    TextAnimationOption("SLIDE_BOUNCE", "Slide Bounce", "Bouncy rise with overshoot"),
    TextAnimationOption("PULSE", "Pulse Loop", "Rhythmic breathing scale"),
    TextAnimationOption("BOUNCE", "Bounce Loop", "Playful vertical hop"),
    TextAnimationOption("3D_FLIP_X", "3D Flip X", "3D perspective tumble on horizontal axis"),
    TextAnimationOption("3D_ROTATE_Y", "3D Spin Y", "3D door swing on vertical axis"),
    TextAnimationOption("3D_DEPTH_WARP", "3D Depth Warp", "Extrudes from deep 3D horizon"),
    TextAnimationOption("3D_SWING", "3D Swing", "Dynamic pendulum in 3D perspective"),
    TextAnimationOption("3D_TUMBLE", "3D Cube Tumble", "Dual-axis tumbling 3D effect"),
    TextAnimationOption("3D_ISOMETRIC", "3D Isometric", "Angled 3D isometric depth"),
    TextAnimationOption("SLIDE_LEFT", "Slide Left", "Enters from the right, moving left"),
    TextAnimationOption("SLIDE_RIGHT", "Slide Right", "Enters from the left, moving right"),
    TextAnimationOption("ZOOM_IN", "Zoom In", "Scales up while fading in"),
    TextAnimationOption("DROP_IN", "Drop In", "Drops from above with a bounce settle"),
    // Text & Overlay Fix Pack v1.2 (22 animations with None).
    TextAnimationOption("SPIN_IN", "Spin In", "Full turn spin while zooming in"),
    TextAnimationOption("GLITCH_IN", "Glitch In", "Deterministic glitch jitter settle"),
    TextAnimationOption("WAVE_IN", "Wave In", "Per-letter wave rise")
)

/** Exit animations, timed at the END of the text layer's window. */
val TEXT_OUTRO_ANIMATIONS = listOf(
    TextAnimationOption("NONE", "None", "Cuts out instantly"),
    TextAnimationOption("FADE_OUT", "Fade Out", "Smooth opacity dissolve"),
    TextAnimationOption("SLIDE_DOWN", "Slide Down", "Sinks down while fading"),
    TextAnimationOption("SHRINK", "Shrink", "Scales down to a point"),
    TextAnimationOption("SLIDE_UP", "Slide Up", "Rises while fading out"),
    TextAnimationOption("SLIDE_LEFT_OUT", "Slide Left Out", "Exits to the left while fading"),
    TextAnimationOption("ZOOM_OUT", "Zoom Out", "Scales up while fading out"),
    TextAnimationOption("BLUR_OUT", "Blur Out", "Blurs away while fading out")
)

/** Gradient fill presets (start → end ARGB), shown in the Text panel. */
val TEXT_GRADIENTS: List<Triple<String, Long, Long>> = listOf(
    Triple("Gold", 0xFFFFD700L, 0xFFFF8C00L),
    Triple("Sunset", 0xFFFF512FL, 0xFFDD2476L),
    Triple("Ocean", 0xFF00E5FFL, 0xFF2979FFL),
    Triple("Mint", 0xFF1DE9B6L, 0xFF00B0FFL),
    Triple("Violet", 0xFFAA00FFL, 0xFFFF00E5L),
    Triple("Ember", 0xFFFFEA00L, 0xFFFF3D00L)
)

@Composable
fun TextPanel(
    overlays: List<TextOverlay>,
    selectedId: String?,
    onAdd: () -> Unit,
    onSelect: (String) -> Unit,
    onTextChange: (String) -> Unit,
    onCommitText: ((overlayId: String, text: String) -> Unit)? = null,
    onColorChange: (Long) -> Unit,
    onBgChange: (Long?) -> Unit,
    onSizeChange: (Float) -> Unit,
    onFontFamilyChange: (String) -> Unit = {},
    onStyleChange: (isBold: Boolean, isItalic: Boolean) -> Unit = { _, _ -> },
    onShadowChange: (Long?) -> Unit = {},
    onAlignChange: (String) -> Unit = {},
    onLetterSpacingChange: (Float) -> Unit = {},
    onLineHeightChange: (Float) -> Unit = {},
    onCurveChange: (Float) -> Unit = {},
    onCaseChange: (String) -> Unit = {},
    onGradientChange: (Pair<Long, Long>?) -> Unit = {},
    // Animations tab live preview (Mega Pack pattern): tapping an
    // animation / moving a duration slider previews the candidate
    // looping on the actual text over the video; the project is
    // untouched until onApplyAnimPreview. animPreview is the
    // in-flight candidate for the selected overlay, or null.
    animPreview: TextAnimationAssist.Candidate? = null,
    onPreviewAnimation: (TextAnimationAssist.Candidate) -> Unit = {},
    onApplyAnimPreview: () -> Unit = {},
    onCancelAnimPreview: () -> Unit = {},
    onAnimationAssist: () -> Unit = {},
    onDuplicate: (String) -> Unit = {},
    onDelete: (String) -> Unit,
    onApplyPreset: (TextPreset) -> Unit = {},
    onApplyStyleGallery: (TextStylePreset) -> Unit = {},
    onStrokeChange: (Long?) -> Unit = {},
    onStrokeWidthChange: (Float) -> Unit = {},
    onShadowAngleChange: (Float) -> Unit = {},
    onShadowDistanceChange: (Float) -> Unit = {},
    onShadowBlurChange: (Float) -> Unit = {},
    onShadowOpacityChange: (Float) -> Unit = {},
    onGlowChange: (Long?) -> Unit = {},
    onGlowBlurChange: (Float) -> Unit = {},
    onBgPaddingChange: (Float) -> Unit = {},
    onBgRadiusChange: (Float) -> Unit = {},
    onBgOpacityChange: (Float) -> Unit = {},
    onApplyDesignMotion: (TextDesignMotionPreset) -> Unit = {},
    // Mega Text Studio: applies one of the 816 renderer-backed looks
    // (Moving/Templates/Colourful/Shapes/Smooth/Creator Pro) to the
    // selected overlay; words and timing stay untouched.
    onApplyMegaPreset: (MegaTextPreset) -> Unit = {},
    // CapCut Style + Motion: applies one of the 280 combos to the
    // selected overlay; words and timing stay untouched.
    onApplyCapCutMotion: (CapCutTextMotionPreset) -> Unit = {},
    // Ready-made titles (220 Templates/Intros/Outros packs): restyles the
    // selected text in place, or adds a new editable text item at the
    // playhead. Returns null on success, else a short error message.
    onApplyTextTemplate: (TextTemplateItem) -> String? = { "Add a clip first" },
    onClose: () -> Unit,
    captionUiState: CaptionUiState = CaptionUiState(),
    onAutoCaptions: () -> Unit = {},
    onClearCaptions: () -> Unit = {},
    onImportSubtitles: (String) -> Unit = {},
    onExportSubtitles: (com.apexstudio.app.data.captions.SubtitleFormat) -> String? = { null },
    onSubtitleError: (String) -> Unit = {},
    onCaptionLanguageChange: (String) -> Unit = {},
    onCaptionTimingChange: (com.apexstudio.app.presentation.viewmodel.CaptionTimingMode) -> Unit = {},
    captionStyleId: String = CaptionStyles.CLASSIC_ID,
    onCaptionStyleChange: (String) -> Unit = {},
    onCaptionStyleApply: ((styleId: String, applyToAll: Boolean) -> Unit)? = null,
    onCancelCaptions: () -> Unit = {},
    hasAutoCaptions: Boolean = false,
    fillerReviewState: CaptionFillerReviewState = CaptionFillerReviewState(),
    onReviewFillers: (List<String>) -> Unit = {},
    onFillerSelected: (String, Boolean) -> Unit = { _, _ -> },
    onApplyFillerRemoval: () -> Unit = {},
    onCloseFillerReview: () -> Unit = {},
    captionTranslateUiState: CaptionTranslateUiState = CaptionTranslateUiState(),
    onCaptionTranslateSourceChange: (String) -> Unit = {},
    onCaptionTranslateTargetChange: (String) -> Unit = {},
    onTranslateCaptions: () -> Unit = {},
    onConfirmCaptionDownload: () -> Unit = {},
    onCancelCaptionTranslation: () -> Unit = {},
    onClearTranslatedCaptions: () -> Unit = {},
    translatedCaptionLanguage: String? = null,
    onToggleRomanUrdu: (Boolean) -> Unit = {},
    onUrduFontSizeChange: (Float) -> Unit = {},
    onUrduTextColorChange: (Long) -> Unit = {},
    onUrduHighlightColorChange: (Long) -> Unit = {},
    onUrduPositionChange: (Float) -> Unit = {},
    onOpenManualLyrics: () -> Unit = {},
    onCloseManualLyrics: () -> Unit = {},
    onApplyManualLyrics: (String) -> Unit = {},
    // One-tap templates: "Text Reveal" adds editable text + walking
    // sticker + keyframed mask at the playhead. Disabled when the
    // project has no clip to attach the text to.
    onApplyTextReveal: () -> Unit = {},
    // Animated Banners pack: applies one banner template as an editable
    // text-lane item at the playhead; null return = success.
    onApplyBanner: (BannerTemplate) -> String? = { "Add a clip first" },
    canApplyTemplate: Boolean = true,
    // Opens the mask panel (shape/feather/invert) for the selected
    // text overlay; mask keyframes live on the timeline gold strip.
    onOpenTextMask: () -> Unit = {},
    // Bubbles tab: apply a bubble template / move its tail / remove it.
    onApplyBubble: (com.apexstudio.app.data.text.TextBubble.BubbleTemplate) -> Unit = {},
    onBubbleTail: (String) -> Unit = {},
    onClearBubble: () -> Unit = {},
    // Presets tab: re-apply a saved look to the selected text item.
    onApplySavedPreset: (com.apexstudio.app.data.text.SavedTextPreset) -> Unit = {},
    // Adds/removes a real shared text keyframe at the current playhead.
    onToggleTextKeyframe: () -> Unit = {},
    initialTab: TextPanelTab = TextPanelTab.EDIT,
    // Direct Banners entry (toolbar/Text hub): open straight into the
    // Animated Banners browser instead of hiding it in Templates.
    initialShowBanners: Boolean = false,
    timelineDurationMs: Long = 0L,
    playheadMs: Long = 0L,
    clipEnds: List<Pair<String, Long>> = emptyList(),
    onRangeChange: ((Long, Long) -> Unit)? = null,
    enableAnimationPreview: Boolean = true,
    onWaveChange: (com.apexstudio.app.data.text.TextWaveSettings, Boolean) -> Unit = { _, _ -> },
    // Text Pack tab: adds the tapped PNG as a sticker layer at the playhead
    // (same layer/export path as stickers, so preview = export).
    onAddTextPackItem: (assetPath: String, category: String, name: String) -> Unit = { _, _, _ -> },
    canAddTextPackItem: Boolean = canApplyTemplate
) {
    val selected = overlays.firstOrNull { it.id == selectedId }
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var showCustomColor by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf("All") }
    var selectedMegaSection by remember { mutableStateOf<MegaTextSection?>(null) }
    var titlePackKind by remember { mutableStateOf(TextPackKind.TEMPLATE) }
    var titleTemplateError by remember { mutableStateOf<String?>(null) }
    var designMotionQuery by remember { mutableStateOf("") }
    var showBanners by remember(initialShowBanners) { mutableStateOf(initialShowBanners) }
    val scrollState = rememberScrollState()
    val settingsContext = LocalContext.current.applicationContext
    val settingsScope = rememberCoroutineScope()
    val fillerWords by remember(settingsContext) {
        SettingsPreferences.captionFillerWords(settingsContext)
    }.collectAsState(initial = CaptionFillerDetector.defaultWords)
    val updateFillerWords: (List<String>) -> Unit = { words ->
        settingsScope.launch { SettingsPreferences.setCaptionFillerWords(settingsContext, words) }
    }

    // Animated Banners browser replaces the panel body while open;
    // applying a banner closes the whole sheet so the animated result
    // is immediately visible on the preview (Text Reveal behaviour).
    if (showBanners) {
        BannerPanel(
            onApply = { template ->
                val result = onApplyBanner(template)
                if (result == null) onClose()
                result
            },
            onClose = { showBanners = false }
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            // Text editing needs enough vertical room for readable labels and
            // the IME; the inner content still scrolls on compact phones.
            .heightIn(max = 420.dp)
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(ApexThemeTokens.current.bgSurface)
            .border(1.dp, ApexThemeTokens.current.border, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Text & Titles",
                color = ApexThemeTokens.current.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                modifier = Modifier.weight(1f)
            )
            // Always-visible top action: creates a new text layer from any
            // tab (previously the only add chip sat inside a LazyRow under
            // "1 · Add or select text" and was easy to miss / scroll away).
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(ApexThemeTokens.current.primary)
                    .clickable(onClick = onAdd)
                    .testTag("text-add-top")
                    .semantics { contentDescription = "Add Text" }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = null,
                    tint = ApexThemeTokens.current.bgDeep,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    "Add Text",
                    color = ApexThemeTokens.current.bgDeep,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Default.Close,
                contentDescription = "Close text",
                tint = ApexThemeTokens.current.primary,
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .clickable { onClose() }
                    .padding(3.dp)
            )
        }

        Spacer(Modifier.height(6.dp))

        // The words being edited, on top — every tab below restyles
        // this text live on the video. Multi-line where the item
        // supports it (bubbles wrap; plain text keeps its line breaks).
        if (selected != null && activeTab != TextPanelTab.CAPTIONS && activeTab != TextPanelTab.PACK) {
            var draftText by remember(selected.id, selected.text) { mutableStateOf(selected.text) }
            val commitDraft = {
                if (onCommitText != null) {
                    onCommitText(selected.id, draftText)
                } else {
                    onTextChange(draftText)
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = if (onCommitText != null) draftText else selected.text,
                    onValueChange = { updated ->
                        draftText = updated
                        if (onCommitText == null) onTextChange(updated)
                    },
                    singleLine = onCommitText != null,
                    minLines = 1,
                    maxLines = if (onCommitText != null) 1 else 2,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { commitDraft() }),
                    placeholder = {
                        Text(
                            com.apexstudio.app.domain.model.TEXT_OVERLAY_PLACEHOLDER,
                            color = ApexThemeTokens.current.textTertiary
                        )
                    },
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = ApexThemeTokens.current.textPrimary,
                        fontSize = 15.sp
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ApexThemeTokens.current.primary,
                        unfocusedBorderColor = ApexThemeTokens.current.border,
                        focusedContainerColor = ApexThemeTokens.current.bgElevated,
                        unfocusedContainerColor = ApexThemeTokens.current.bgElevated,
                        cursorColor = ApexThemeTokens.current.primary
                    ),
                    modifier = Modifier.weight(1f).testTag("text-content-field")
                )
                if (onCommitText != null) {
                    IconButton(
                        onClick = { commitDraft() },
                        modifier = Modifier.testTag("text-commit-button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Save text",
                            tint = ApexThemeTokens.current.primary
                        )
                    }
                    IconButton(
                        onClick = { draftText = selected.text },
                        modifier = Modifier.testTag("text-cancel-button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cancel text edit",
                            tint = ApexThemeTokens.current.textSecondary
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        // Keep navigation in the panel chrome so it remains reachable while
        // browsing a long font, caption, or preset collection below.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .clip(RoundedCornerShape(10.dp))
                .background(ApexThemeTokens.current.bgElevated)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(
                TextPanelTab.PRESETS to "Templates",
                TextPanelTab.EDIT to "Edit",
                TextPanelTab.STYLES to "Styles",
                TextPanelTab.EFFECTS to "Effects",
                TextPanelTab.ANIMATION to "Anim",
                TextPanelTab.BUBBLES to "Bubbles",
                TextPanelTab.SAVED_PRESETS to "Presets",
                TextPanelTab.CAPTIONS to "Auto captions",
                TextPanelTab.PACK to "Pack"
            ).forEach { (tab, label) ->
                val isSel = activeTab == tab
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSel) ApexThemeTokens.current.primary else Color.Transparent)
                        .clickable { activeTab = tab }
                        .testTag("text-tab-${tab.name.lowercase()}")
                        .semantics { this.selected = isSel }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        color = if (isSel) ApexThemeTokens.current.bgDeep else ApexThemeTokens.current.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .testTag("text-panel-content-scroll")
        ) {

        if (activeTab == TextPanelTab.PACK) {
            TextPackSection(
                onAddItem = onAddTextPackItem,
                canAdd = canAddTextPackItem,
                modifier = Modifier.fillMaxWidth().height(520.dp)
            )
            return@Column
        }

        if (activeTab != TextPanelTab.CAPTIONS && activeTab != TextPanelTab.PACK) Text(
            "Add text → type your words → choose a sample style → drag it on the preview. Set timing on the timeline.",
            color = ApexThemeTokens.current.textSecondary,
            fontSize = 10.sp,
            lineHeight = 13.sp,
            modifier = Modifier.fillMaxWidth().testTag("text-quick-guide")
        )
        if (activeTab != TextPanelTab.CAPTIONS && activeTab != TextPanelTab.PACK) Spacer(Modifier.height(6.dp))

        if (activeTab != TextPanelTab.CAPTIONS && activeTab != TextPanelTab.PACK) Text("1 · Add or select text", color = ApexThemeTokens.current.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        // Text layer chips: one per editable overlay, plus the explicit add action.
        if (activeTab != TextPanelTab.CAPTIONS && activeTab != TextPanelTab.PACK) LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            item {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(ApexThemeTokens.current.primary.copy(alpha = 0.15f))
                        .border(1.dp, ApexThemeTokens.current.primary, RoundedCornerShape(8.dp))
                        .clickable { onAdd() }
                        .testTag("text-add-overlay")
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Add, null,
                            tint = ApexThemeTokens.current.primary,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "Add text",
                            color = ApexThemeTokens.current.primary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            items(overlays, key = { it.id }) { o ->
                val sel = o.id == selectedId
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (sel) ApexThemeTokens.current.primary.copy(alpha = 0.2f)
                            else ApexThemeTokens.current.bgElevated
                        )
                        .border(
                            1.dp,
                            if (sel) ApexThemeTokens.current.primary else ApexThemeTokens.current.border,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { onSelect(o.id) }
                        .testTag("text-overlay-${o.id}")
                        .semantics {
                            this.selected = sel
                            contentDescription = "Text layer: ${o.text.ifBlank { "Text" }}"
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        o.text.ifBlank { "Text" },
                        color = if (sel) ApexThemeTokens.current.primary else ApexThemeTokens.current.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }

        if (activeTab != TextPanelTab.CAPTIONS) Spacer(Modifier.height(8.dp))
        if (selected != null && activeTab != TextPanelTab.CAPTIONS && activeTab != TextPanelTab.PACK) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Text(
                    text = "◇  Keyframe",
                    color = ApexThemeTokens.current.primary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleTextKeyframe)
                        .testTag("text-keyframe-action")
                        .semantics { contentDescription = "Toggle text keyframe at playhead" }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                )
            }
            Spacer(Modifier.height(4.dp))
        }

        // Keep this advanced multi-layer template beside the style gallery,
        // not in front of the basic Add text flow.
        if (activeTab == TextPanelTab.PRESETS) Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (canApplyTemplate) ApexThemeTokens.current.secondary.copy(alpha = 0.24f)
                    else ApexThemeTokens.current.bgElevated
                )
                .border(
                    1.dp,
                    if (canApplyTemplate) ApexThemeTokens.current.secondary else ApexThemeTokens.current.border,
                    RoundedCornerShape(10.dp)
                )
                .clickable(enabled = canApplyTemplate) { onApplyTextReveal() }
                .padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("✨", fontSize = 16.sp)
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Text Reveal template",
                        color = if (canApplyTemplate) ApexThemeTokens.current.textPrimary else ApexThemeTokens.current.textTertiary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (canApplyTemplate) "Adds sample text, a sticker and a reveal mask at the playhead"
                        else "Add a video clip first",
                        color = ApexThemeTokens.current.textSecondary,
                        fontSize = 10.sp
                    )
                }
            }
        }


        // Animated Banners pack entry (round-2 feedback): festival,
        // celebration, lower-third, CTA, sale, news and quote banners.
        if (activeTab == TextPanelTab.PRESETS) {
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (canApplyTemplate) ApexThemeTokens.current.primary.copy(alpha = 0.18f)
                        else ApexThemeTokens.current.bgElevated
                    )
                    .border(
                        1.dp,
                        if (canApplyTemplate) ApexThemeTokens.current.primary
                        else ApexThemeTokens.current.border,
                        RoundedCornerShape(10.dp)
                    )
                    .clickable(enabled = canApplyTemplate) { showBanners = true }
                    .testTag("text-animated-banners-entry")
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("✨", fontSize = 16.sp)
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Animated Banners · ${BannerTemplates.templates.size}",
                            color = ApexThemeTokens.current.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (canApplyTemplate)
                                "Festival, birthday, name bars, CTA, sale and title banners — animated, words editable"
                            else "Add a video clip first",
                            color = ApexThemeTokens.current.textSecondary,
                            fontSize = 10.sp
                        )
                    }
                    Text("›", color = ApexThemeTokens.current.primary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (activeTab != TextPanelTab.CAPTIONS) Spacer(Modifier.height(10.dp))

        // Recognition creates overlays; it must not require one to exist first.
        if (activeTab == TextPanelTab.CAPTIONS) {
            AutoCaptionsTab(
                captionUiState = captionUiState,
                onAutoCaptions = onAutoCaptions,
                onClearCaptions = onClearCaptions,
                onImportSubtitles = onImportSubtitles,
                onExportSubtitles = onExportSubtitles,
                onSubtitleError = onSubtitleError,
                onLanguageChange = onCaptionLanguageChange,
                onTimingChange = onCaptionTimingChange,
                onCancelCaptions = onCancelCaptions,
                hasAutoCaptions = hasAutoCaptions,
                captionStyleId = captionStyleId,
                onCaptionStyleChange = onCaptionStyleChange,
                onCaptionStyleApply = onCaptionStyleApply,
                fillerWords = fillerWords,
                onFillerWordsChange = updateFillerWords,
                fillerReviewState = fillerReviewState,
                onReviewFillers = { onReviewFillers(fillerWords) },
                onFillerSelected = onFillerSelected,
                onApplyFillerRemoval = onApplyFillerRemoval,
                onCloseFillerReview = onCloseFillerReview,
                captionTranslateUiState = captionTranslateUiState,
                onCaptionTranslateSourceChange = onCaptionTranslateSourceChange,
                onCaptionTranslateTargetChange = onCaptionTranslateTargetChange,
                onTranslateCaptions = onTranslateCaptions,
                onConfirmCaptionDownload = onConfirmCaptionDownload,
                onCancelCaptionTranslation = onCancelCaptionTranslation,
                onClearTranslatedCaptions = onClearTranslatedCaptions,
                translatedCaptionLanguage = translatedCaptionLanguage
            )
            return@Column
        }
        val galleryTab = activeTab == TextPanelTab.PRESETS || activeTab == TextPanelTab.EFFECTS ||
            activeTab == TextPanelTab.BUBBLES || activeTab == TextPanelTab.SAVED_PRESETS
        if (selected == null && !galleryTab) {
            Text(
                if (activeTab == TextPanelTab.PRESETS) "Start with a sample style" else "2 · Add your words",
                color = ApexThemeTokens.current.primary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                if (activeTab == TextPanelTab.PRESETS) {
                    "Tap a preview to add a styled “Your title” layer, then edit the words and place it on the video."
                } else {
                    "Choose Add text above, then type your title and drag it on the video. Use Styles to apply a text look."
                },
                color = ApexThemeTokens.current.textSecondary, fontSize = 11.sp, lineHeight = 15.sp,
                modifier = Modifier.padding(vertical = 8.dp))
            if (activeTab == TextPanelTab.PRESETS) {
                val starterStyles = remember { TextDesignMotionPack.presets.take(8) }
                Text("Real style + motion previews", color = ApexThemeTokens.current.textTertiary, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.fillMaxWidth().height(76.dp).testTag("text-empty-style-gallery")
                ) {
                    items(starterStyles, key = { it.id }) { preset ->
                        TextDesignMotionSampleCard(preset, false, "text-empty-style-${preset.id}") {
                            onApplyDesignMotion(preset)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            Box(
                modifier = Modifier.fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ApexThemeTokens.current.primary)
                    .clickable(role = Role.Button, onClick = onAdd)
                    .testTag("text-empty-add")
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = ApexThemeTokens.current.bgDeep)
                    Spacer(Modifier.width(6.dp))
                    Text("Add text to video", color = ApexThemeTokens.current.bgDeep, fontWeight = FontWeight.SemiBold)
                }
            }
            return@Column
        }

        if (selected == null && galleryTab) {
            Text(
                "Tap one to add it to the video, then edit the words above.",
                color = ApexThemeTokens.current.textSecondary, fontSize = 11.sp,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }
        Text(
            if (galleryTab) "2 · Choose a look" else "2 · Edit your text",
            color = ApexThemeTokens.current.primary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
        if (activeTab == TextPanelTab.EDIT) {
            // Prince, 14 Dec 2026: edit khulte hi style/colour/
            // animation/font sab yahin dikhen, alag tab dhoondhna na pare.
            Text("Style · Colour · Animation · Font — sab yahin, cards side par scroll karo",
                color = ApexThemeTokens.current.textTertiary, fontSize = 9.sp,
                modifier = Modifier.padding(top = 4.dp).testTag("text-style-tab-hint"))
        }

        // Mask row: shape/feather/invert for the selected text, edited
        // in the Mask panel. A mask with keyframes shows the gold
        // strip on the timeline text lane (drag diamonds to retime).
        if (activeTab == TextPanelTab.ANIMATION && selected != null) Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(ApexThemeTokens.current.bgElevated)
                .border(1.dp, ApexThemeTokens.current.border, RoundedCornerShape(10.dp))
                .clickable { onOpenTextMask() }
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text("🎭", fontSize = 14.sp)
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Mask",
                    color = ApexThemeTokens.current.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    if (selected.mask == null) "No mask — tap to add a reveal / shape mask"
                    else {
                        val shape = selected.mask?.shape?.label ?: "Mask"
                        val kf = if (selected.maskKeyframes.isNotEmpty())
                            " • ${selected.maskKeyframes.size} keyframes" else ""
                        "$shape$ kf — tap to edit"
                    },
                    color = ApexThemeTokens.current.textSecondary,
                    fontSize = 10.sp
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        when (activeTab) {
            TextPanelTab.EDIT, TextPanelTab.STYLES -> {
              if (selected != null) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(end = 4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (selected != null && onRangeChange != null && timelineDurationMs > 0L) {
                        item(key = "text-duration-range-${selected.id}") {
                            Column(Modifier.width(300.dp)) {
                                TextDurationRangeCard(
                                    overlay = selected,
                                    timelineDurationMs = timelineDurationMs,
                                    playheadMs = playheadMs,
                                    clipEnds = clipEnds,
                                    onRangeChange = onRangeChange
                                )
                            }
                        }
                    }
                    if (activeTab == TextPanelTab.EDIT) item(key = "text-quick-style-anim") {
                        TextFeatureCard("Style · Colour · Animation") {
                            Text("Text colour", color = ApexThemeTokens.current.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(0xFFFFFFFFL, 0xFF000000L, 0xFFFFD54FL, 0xFF00E5FFL, 0xFFFF4081L, 0xFF69F0AEL).forEach { c ->
                                    Box(
                                        modifier = Modifier.size(30.dp).clip(CircleShape)
                                            .background(Color(c.toInt()))
                                            .border(1.dp, ApexThemeTokens.current.border, CircleShape)
                                            .clickable { onColorChange(c) }
                                            .testTag("text-quick-colour-$c")
                                    )
                                }
                            }
                            Text("Banner pill (background)", color = ApexThemeTokens.current.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(0xCC000000L, 0xFFFFFFFFL, 0xFFFF4081L, 0xFF2979FFL).forEach { c ->
                                    Box(
                                        modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp))
                                            .background(Color(c.toInt()))
                                            .border(1.dp, ApexThemeTokens.current.border, RoundedCornerShape(8.dp))
                                            .clickable { onBgChange(c) }
                                            .testTag("text-quick-pill-$c")
                                    )
                                }
                                Box(
                                    modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp))
                                        .background(ApexThemeTokens.current.bgElevated)
                                        .border(1.dp, ApexThemeTokens.current.border, RoundedCornerShape(8.dp))
                                        .clickable { onBgChange(null) }
                                        .testTag("text-quick-pill-none"),
                                    contentAlignment = Alignment.Center
                                ) { Text("✕", color = ApexThemeTokens.current.textPrimary, fontSize = 12.sp) }
                            }
                            Text("Animation (tap = lag gaya)", color = ApexThemeTokens.current.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            TEXT_ANIMATIONS.take(8).forEach { opt ->
                                val isSel = selected.animationType == opt.id
                                Box(
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                        .background(if (isSel) ApexThemeTokens.current.primary.copy(alpha = 0.18f) else ApexThemeTokens.current.bgElevated)
                                        .border(1.dp, if (isSel) ApexThemeTokens.current.primary else ApexThemeTokens.current.border, RoundedCornerShape(8.dp))
                                        .clickable {
                                            onPreviewAnimation(
                                                TextAnimationAssist.Candidate(
                                                    introType = opt.id,
                                                    outroType = selected.outroAnimationType,
                                                    introDurationMs = selected.animationDurationMs,
                                                    outroDurationMs = selected.outroAnimationDurationMs,
                                                    staggerMode = selected.staggerMode,
                                                    staggerAmount = selected.staggerAmount
                                                )
                                            )
                                            onApplyAnimPreview()
                                        }
                                        .padding(horizontal = 10.dp, vertical = 7.dp)
                                        .testTag("text-quick-anim-${opt.id}")
                                ) {
                                    Text(opt.label, color = ApexThemeTokens.current.textPrimary, fontSize = 12.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium)
                                }
                            }
                            Text("Bold / Italic", color = ApexThemeTokens.current.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                                        .background(if (selected.isBold) ApexThemeTokens.current.primary.copy(alpha = 0.18f) else ApexThemeTokens.current.bgElevated)
                                        .border(1.dp, ApexThemeTokens.current.border, RoundedCornerShape(8.dp))
                                        .clickable { onStyleChange(!selected.isBold, selected.isItalic) }
                                        .padding(horizontal = 14.dp, vertical = 7.dp)
                                ) { Text("B", color = ApexThemeTokens.current.textPrimary, fontWeight = FontWeight.Bold) }
                                Box(
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                                        .background(if (selected.isItalic) ApexThemeTokens.current.primary.copy(alpha = 0.18f) else ApexThemeTokens.current.bgElevated)
                                        .border(1.dp, ApexThemeTokens.current.border, RoundedCornerShape(8.dp))
                                        .clickable { onStyleChange(selected.isBold, !selected.isItalic) }
                                        .padding(horizontal = 14.dp, vertical = 7.dp)
                                ) { Text("I", color = ApexThemeTokens.current.textPrimary, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic) }
                            }
                        }
                    }
                    if (activeTab == TextPanelTab.EDIT) item {
                        TextFeatureCard("Font") {


                // Numerical font size control with - and + buttons and slider
                val currentSizeSp = (20f * selected.sizeScale).toInt()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Size",
                        color = ApexThemeTokens.current.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.width(44.dp)
                    )

                    // Decrement button
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(ApexThemeTokens.current.bgElevated)
                            .border(1.dp, ApexThemeTokens.current.border, CircleShape)
                            .clickable {
                                onSizeChange((selected.sizeScale - 0.1f).coerceIn(0.4f, 4f))
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("-", color = ApexThemeTokens.current.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }

                    // Slider
                    Slider(
                        value = selected.sizeScale.coerceIn(0.4f, 4f),
                        onValueChange = onSizeChange,
                        valueRange = 0.4f..4f,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = ApexThemeTokens.current.primary,
                            activeTrackColor = ApexThemeTokens.current.primary,
                            inactiveTrackColor = ApexThemeTokens.current.bgElevated
                        )
                    )

                    // Increment button
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(ApexThemeTokens.current.bgElevated)
                            .border(1.dp, ApexThemeTokens.current.border, CircleShape)
                            .clickable {
                                onSizeChange((selected.sizeScale + 0.1f).coerceIn(0.4f, 4f))
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+", color = ApexThemeTokens.current.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }

                    Spacer(Modifier.width(8.dp))

                    // Exact SP badge
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(ApexThemeTokens.current.primary.copy(alpha = 0.18f))
                            .border(1.dp, ApexThemeTokens.current.primary, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Text(
                            "${currentSizeSp}sp",
                            color = ApexThemeTokens.current.primary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Bundled OFL font picker — chips render in the actual
                // typeface so WYSIWYG matches the exported video.
                // Phase 4: ensure the 36 Google Fonts are registered before
                // the grouped picker reads them (runs before first read).
                val fontCtx = LocalContext.current
                var fontRefresh by remember { mutableIntStateOf(0) }
                var fontImportMsg by remember { mutableStateOf<String?>(null) }
                var fontQuery by remember { mutableStateOf("") }
                var favouriteFonts by remember {
                    mutableStateOf(
                        fontCtx.getSharedPreferences("font_favourites", android.content.Context.MODE_PRIVATE)
                            .getStringSet("keys", emptySet())?.toSet() ?: emptySet()
                    )
                }
                val fontGroups = remember(fontRefresh, fontQuery, favouriteFonts) {
                    TextFontRegistry.init(fontCtx)
                    val q = fontQuery.trim().lowercase()
                    val filtered = TEXT_FONT_GROUPS.map { (cat, options) ->
                        cat to options.filter { (key, label) ->
                            q.isEmpty() || label.lowercase().contains(q) || key.lowercase().contains(q)
                        }
                    }.filter { it.second.isNotEmpty() }
                    val favs = TEXT_FONT_GROUPS.flatMap { it.second }
                        .filter { it.first in favouriteFonts }
                        .filter { q.isEmpty() || it.second.lowercase().contains(q) }
                    if (favs.isNotEmpty()) listOf("★ Favourites" to favs) + filtered else filtered
                }
                val recentFontKeys = remember(fontRefresh) {
                    com.apexstudio.app.data.text.UserFontStore.recentKeys(fontCtx)
                }
                val fontImportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                    androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        val result = com.apexstudio.app.data.text.UserFontStore.importFont(fontCtx, uri)
                        result.onSuccess { font ->
                            TextFontRegistry.refreshUserFonts(fontCtx)
                            com.apexstudio.app.data.text.UserFontStore.recordRecent(fontCtx, font.key)
                            fontImportMsg = "Font lag gaya: ${font.label}"
                            fontRefresh++
                            onFontFamilyChange(font.key)
                        }.onFailure { e ->
                            fontImportMsg = e.message ?: "Font nahi laga, .ttf ya .otf file chuno"
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(ApexThemeTokens.current.primary)
                            .clickable {
                                fontImportLauncher.launch(
                                    arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "application/octet-stream", "*/*")
                                )
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text("Import font (.ttf / .otf)", color = ApexThemeTokens.current.bgDeep, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    if (recentFontKeys.isNotEmpty()) {
                        Text("Recent: " + recentFontKeys.take(3).joinToString(", ") {
                            TextFontRegistry.find(it)?.label ?: it
                        }, color = ApexThemeTokens.current.textSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                fontImportMsg?.let { msg ->
                    Spacer(Modifier.height(4.dp))
                    Text(msg, color = ApexThemeTokens.current.primary, fontSize = 10.sp)
                }
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = fontQuery,
                    onValueChange = { fontQuery = it },
                    singleLine = true,
                    placeholder = { Text("Font dhoondo — Montserrat, Poppins…", color = ApexThemeTokens.current.textTertiary) },
                    modifier = Modifier.fillMaxWidth().testTag("font-search-field")
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Font (${fontGroups.sumOf { it.second.size }} styles) — ★ dabao favourite ke liye",
                    color = ApexThemeTokens.current.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                // Font categories and their WYSIWYG chips are browsed as
                // horizontal groups rather than a tall multi-row font grid.
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(fontGroups, key = { it.first }) { (category, options) ->
                        Column(modifier = Modifier.width(278.dp)) {
                            Text(
                                category.uppercase(),
                                color = ApexThemeTokens.current.textSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(options, key = { it.first }) { (fontKey, fontLabel) ->
                                    val isSel = selected.fontFamily.equals(fontKey, ignoreCase = true)
                                    val chipFont = rememberTextFontFamily(fontKey, selected.isBold, selected.isItalic)
                                    Box(
                                        modifier = Modifier
                                            .width(92.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (isSel) ApexThemeTokens.current.primary.copy(alpha = 0.2f)
                                                else ApexThemeTokens.current.bgElevated
                                            )
                                            .border(
                                                1.dp,
                                                if (isSel) ApexThemeTokens.current.primary else ApexThemeTokens.current.border,
                                                RoundedCornerShape(8.dp)
                                            )
                                            .clickable { com.apexstudio.app.data.text.UserFontStore.recordRecent(fontCtx, fontKey); onFontFamilyChange(fontKey) }
                                            .padding(horizontal = 6.dp, vertical = 7.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            // Preview the user's own words in
                                            // this font, not just its name.
                                            Text(
                                                selected.text.ifBlank { fontLabel }.take(14),
                                                color = if (isSel) ApexThemeTokens.current.primary else ApexThemeTokens.current.textPrimary,
                                                fontSize = 13.sp,
                                                fontFamily = chipFont,
                                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                (if (fontKey in favouriteFonts) "★ " else "☆ ") + fontLabel,
                                                color = ApexThemeTokens.current.textTertiary,
                                                fontSize = 8.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.clickable {
                                                    favouriteFonts = if (fontKey in favouriteFonts)
                                                        favouriteFonts - fontKey else favouriteFonts + fontKey
                                                    fontCtx.getSharedPreferences("font_favourites", android.content.Context.MODE_PRIVATE)
                                                        .edit().putStringSet("keys", favouriteFonts).apply()
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                        }
                    }
                    item {
                        TextFeatureCard("Style & Color") {

                // Bold / Italic toggles
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Style",
                        color = ApexThemeTokens.current.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.width(44.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        // Bold toggle
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected.isBold) ApexThemeTokens.current.primary.copy(alpha = 0.25f) else ApexThemeTokens.current.bgElevated)
                                .border(1.dp, if (selected.isBold) ApexThemeTokens.current.primary else ApexThemeTokens.current.border, RoundedCornerShape(8.dp))
                                .clickable { onStyleChange(!selected.isBold, selected.isItalic) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("B", color = if (selected.isBold) ApexThemeTokens.current.primary else ApexThemeTokens.current.textPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }

                        // Italic toggle
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected.isItalic) ApexThemeTokens.current.primary.copy(alpha = 0.25f) else ApexThemeTokens.current.bgElevated)
                                .border(1.dp, if (selected.isItalic) ApexThemeTokens.current.primary else ApexThemeTokens.current.border, RoundedCornerShape(8.dp))
                                .clickable { onStyleChange(selected.isBold, !selected.isItalic) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("I", color = if (selected.isItalic) ApexThemeTokens.current.primary else ApexThemeTokens.current.textPrimary, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, fontSize = 11.sp)
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Text colour swatches
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Color",
                        color = ApexThemeTokens.current.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.width(44.dp)
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        items(textColors(), key = { it }) { c ->
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(Color(c.toInt()))
                                    .border(
                                        2.dp,
                                        if (selected.colorArgb == c) ApexThemeTokens.current.primary
                                        else ApexThemeTokens.current.border,
                                        CircleShape
                                    )
                                    .clickable { onColorChange(c); showCustomColor = false },
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected.colorArgb == c) {
                                    Icon(
                                        Icons.Default.Check, null,
                                        tint = if (c == 0xFFFFFFFFL || c == 0xFFFFC400L || c == 0xFF00E5FFL) ApexThemeTokens.current.bgDeep else ApexThemeTokens.current.textPrimary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                        // Phase 4: custom HSV picker entry.
                        item {
                            val isCustom = textColors().none { it == selected.colorArgb }
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.sweepGradient(
                                            listOf(
                                                Color.Red, Color.Yellow, Color.Green,
                                                Color.Cyan, Color.Blue, Color.Magenta, Color.Red
                                            )
                                        )
                                    )
                                    .border(
                                        2.dp,
                                        if (showCustomColor || isCustom) ApexThemeTokens.current.primary
                                        else ApexThemeTokens.current.border,
                                        CircleShape
                                    )
                                    .clickable { showCustomColor = !showCustomColor },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Add, null,
                                    tint = ApexThemeTokens.current.textPrimary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }

                // Phase 4: expandable HSV color picker.
                if (showCustomColor && selected != null) {
                    Spacer(Modifier.height(8.dp))
                    com.apexstudio.app.ui.components.HsvColorPicker(
                        initialColor = Color(selected.colorArgb.toInt()),
                        onColorChange = { c ->
                            // ARGB Long without toArgb() (kept explicit).
                            val a = 0xFF
                            val r = (c.red * 255).roundToInt().coerceIn(0, 255)
                            val g = (c.green * 255).roundToInt().coerceIn(0, 255)
                            val b = (c.blue * 255).roundToInt().coerceIn(0, 255)
                            onColorChange(
                                ((a shl 24) or (r shl 16) or (g shl 8) or b).toLong()
                                    and 0xFFFFFFFFL
                            )
                        }
                    )
                }

                Spacer(Modifier.height(8.dp))

                // Background Pill Options
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Pill",
                        color = ApexThemeTokens.current.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.width(44.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        pillOptions().forEach { (label, argb) ->
                            val sel = selected.bgArgb == argb
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (sel) ApexThemeTokens.current.primary.copy(alpha = 0.2f)
                                        else ApexThemeTokens.current.bgElevated
                                    )
                                    .border(
                                        1.dp,
                                        if (sel) ApexThemeTokens.current.primary else ApexThemeTokens.current.border,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { onBgChange(argb) }
                                    .padding(horizontal = 9.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    label,
                                    color = if (sel) ApexThemeTokens.current.primary else ApexThemeTokens.current.textSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Text Shadow / Glow toggle
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Glow",
                        color = ApexThemeTokens.current.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.width(44.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            "None" to null,
                            "Black Shadow" to 0xCC000000L,
                            "Cyan Glow" to 0xFF00E5FFL,
                            "Yellow Glow" to 0xFFFFC400L,
                            "Neon Pink" to 0xFFFF2D55L
                        ).forEach { (label, argb) ->
                            val sel = selected.shadowColorArgb == argb
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) ApexThemeTokens.current.primary.copy(alpha = 0.2f) else ApexThemeTokens.current.bgElevated)
                                    .border(1.dp, if (sel) ApexThemeTokens.current.primary else ApexThemeTokens.current.border, RoundedCornerShape(8.dp))
                                    .clickable { onShadowChange(argb) }
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(label, color = if (sel) ApexThemeTokens.current.primary else ApexThemeTokens.current.textPrimary, fontSize = 10.sp)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                        }
                    }
                    item {
                        TextFeatureCard("Outline, Shadow, Glow & Pill") {

                // Stroke colour chips (the stroke only renders when a colour is set)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Outline",
                        color = ApexThemeTokens.current.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.width(52.dp)
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val strokeOptions: List<Pair<String, Long?>> = listOf(
                            "None" to null,
                            "Black" to 0xFF000000L,
                            "White" to 0xFFFFFFFFL,
                            "Yellow" to 0xFFFFEA00L,
                            "Red" to 0xFFFF1744L,
                            "Cyan" to 0xFF00E5FFL
                        )
                        items(strokeOptions, key = { it.first }) { (label, argb) ->
                            val sel = selected.strokeColorArgb == argb
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) ApexThemeTokens.current.primary.copy(alpha = 0.2f) else ApexThemeTokens.current.bgElevated)
                                    .border(1.dp, if (sel) ApexThemeTokens.current.primary else ApexThemeTokens.current.border, RoundedCornerShape(8.dp))
                                    .clickable { onStrokeChange(argb) }
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(label, color = if (sel) ApexThemeTokens.current.primary else ApexThemeTokens.current.textPrimary, fontSize = 10.sp)
                            }
                        }
                    }
                }
                if (selected.strokeColorArgb != null) {
                    StyleSliderRow("Outline width", selected.strokeWidthScale.coerceIn(0f, 3f), 0f..3f, "%.1fx") { onStrokeWidthChange(it) }
                }

                Spacer(Modifier.height(8.dp))

                // Shadow geometry (the Shadow colour chips live in Style & Color)
                if (selected.shadowColorArgb != null) {
                    StyleSliderRow("Shadow angle", selected.shadowAngleDeg.coerceIn(0f, 360f), 0f..360f, "%.0f°") { onShadowAngleChange(it) }
                    StyleSliderRow("Shadow distance", selected.shadowDistanceScale.coerceIn(0f, 3f), 0f..3f, "%.1fx") { onShadowDistanceChange(it) }
                    StyleSliderRow("Shadow blur", selected.shadowBlurScale.coerceIn(0f, 3f), 0f..3f, "%.1fx") { onShadowBlurChange(it) }
                    StyleSliderRow("Shadow opacity", selected.shadowOpacity.coerceIn(0f, 1f), 0f..1f, "%.2f") { onShadowOpacityChange(it) }
                    Spacer(Modifier.height(8.dp))
                }

                // Real glow: a bloom colour distinct from the drop shadow
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Glow fx",
                        color = ApexThemeTokens.current.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.width(52.dp)
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val glowOptions: List<Pair<String, Long?>> = listOf(
                            "None" to null,
                            "Cyan" to 0xFF00E5FFL,
                            "Pink" to 0xFFFF2D95L,
                            "Gold" to 0xFFFFC400L,
                            "Green" to 0xFF00FF66L,
                            "Violet" to 0xFFAA00FFL,
                            "Red" to 0xFFFF1744L
                        )
                        items(glowOptions, key = { it.first }) { (label, argb) ->
                            val sel = selected.glowColorArgb == argb
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) ApexThemeTokens.current.primary.copy(alpha = 0.2f) else ApexThemeTokens.current.bgElevated)
                                    .border(1.dp, if (sel) ApexThemeTokens.current.primary else ApexThemeTokens.current.border, RoundedCornerShape(8.dp))
                                    .clickable { onGlowChange(argb) }
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(label, color = if (sel) ApexThemeTokens.current.primary else ApexThemeTokens.current.textPrimary, fontSize = 10.sp)
                            }
                        }
                    }
                }
                if (selected.glowColorArgb != null) {
                    StyleSliderRow("Glow blur", selected.glowBlurScale.coerceIn(0f, 3f), 0f..3f, "%.1fx") { onGlowBlurChange(it) }
                }

                // Pill geometry (the Pill colour options live in Style & Color)
                if (selected.bgArgb != null) {
                    Spacer(Modifier.height(8.dp))
                    StyleSliderRow("Pill padding", selected.bgPaddingScale.coerceIn(0.25f, 2.5f), 0.25f..2.5f, "%.2fx") { onBgPaddingChange(it) }
                    StyleSliderRow("Pill roundness", selected.bgCornerRadiusScale.coerceIn(0f, 3f), 0f..3f, "%.1fx") { onBgRadiusChange(it) }
                    StyleSliderRow("Pill opacity", selected.bgOpacity.coerceIn(0f, 1f), 0f..1f, "%.2f") { onBgOpacityChange(it) }
                }

                        }
                    }
                    item {
                        TextFeatureCard("Layout") {
                // Text alignment relative to the anchor point
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Align",
                        color = ApexThemeTokens.current.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.width(44.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("LEFT" to "Left", "CENTER" to "Center", "RIGHT" to "Right").forEach { (key, label) ->
                            val sel = selected.textAlign.equals(key, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) ApexThemeTokens.current.primary.copy(alpha = 0.2f) else ApexThemeTokens.current.bgElevated)
                                    .border(1.dp, if (sel) ApexThemeTokens.current.primary else ApexThemeTokens.current.border, RoundedCornerShape(8.dp))
                                    .clickable { onAlignChange(key) }
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    label,
                                    color = if (sel) ApexThemeTokens.current.primary else ApexThemeTokens.current.textPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Letter spacing slider
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Spacing",
                        color = ApexThemeTokens.current.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.width(44.dp)
                    )
                    Slider(
                        value = selected.letterSpacingEm.coerceIn(-0.2f, 0.5f),
                        onValueChange = onLetterSpacingChange,
                        valueRange = -0.2f..0.5f,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = ApexThemeTokens.current.primary,
                            activeTrackColor = ApexThemeTokens.current.primary,
                            inactiveTrackColor = ApexThemeTokens.current.bgElevated
                        )
                    )
                    Text(
                        String.format("%.2f", selected.letterSpacingEm),
                        color = ApexThemeTokens.current.primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 6.dp).width(34.dp)
                    )
                }

                // Line height slider (multi-line titles)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Lines",
                        color = ApexThemeTokens.current.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.width(44.dp)
                    )
                    Slider(
                        value = selected.lineHeightScale.coerceIn(0.7f, 2f),
                        onValueChange = onLineHeightChange,
                        valueRange = 0.7f..2f,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = ApexThemeTokens.current.primary,
                            activeTrackColor = ApexThemeTokens.current.primary,
                            inactiveTrackColor = ApexThemeTokens.current.bgElevated
                        )
                    )
                    Text(
                        String.format("%.2f", selected.lineHeightScale),
                        color = ApexThemeTokens.current.primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 6.dp).width(34.dp)
                    )
                }

                // Curve — gol/arch text (premium, 15 Dec 2026)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Curve",
                        color = ApexThemeTokens.current.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.width(44.dp)
                    )
                    Slider(
                        value = selected.curveAmount.coerceIn(-1f, 1f),
                        onValueChange = onCurveChange,
                        valueRange = -1f..1f,
                        modifier = Modifier.weight(1f).testTag("text-curve-slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = ApexThemeTokens.current.primary,
                            activeTrackColor = ApexThemeTokens.current.primary,
                            inactiveTrackColor = ApexThemeTokens.current.bgElevated
                        )
                    )
                    Text(
                        String.format("%+.0f%%", selected.curveAmount * 100f),
                        color = ApexThemeTokens.current.primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 6.dp).width(40.dp)
                    )
                }

                // Case — ABC / abc / Abc (premium, 15 Dec 2026)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Case",
                        color = ApexThemeTokens.current.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.width(44.dp)
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("NONE" to "Asal", "UPPER" to "ABC", "LOWER" to "abc", "TITLE" to "Abc")) { (id, label) ->
                            val sel = selected.textCase.uppercase(java.util.Locale.ROOT) == id
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) ApexThemeTokens.current.primary.copy(alpha = 0.2f) else ApexThemeTokens.current.bgElevated)
                                    .border(1.dp, if (sel) ApexThemeTokens.current.primary else ApexThemeTokens.current.border, RoundedCornerShape(8.dp))
                                    .clickable { onCaseChange(id) }
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                                    .testTag("text-case-$id")
                            ) {
                                Text(label, color = if (sel) ApexThemeTokens.current.primary else ApexThemeTokens.current.textPrimary, fontSize = 10.sp)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Gradient fill presets
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Gradient",
                        color = ApexThemeTokens.current.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.width(44.dp)
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            val sel = selected.gradientStartArgb == null
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) ApexThemeTokens.current.primary.copy(alpha = 0.2f) else ApexThemeTokens.current.bgElevated)
                                    .border(1.dp, if (sel) ApexThemeTokens.current.primary else ApexThemeTokens.current.border, RoundedCornerShape(8.dp))
                                    .clickable { onGradientChange(null) }
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Text("None", color = if (sel) ApexThemeTokens.current.primary else ApexThemeTokens.current.textPrimary, fontSize = 10.sp)
                            }
                        }
                        items(TEXT_GRADIENTS, key = { it.first }) { (label, start, end) ->
                            val sel = selected.gradientStartArgb == start && selected.gradientEndArgb == end
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        androidx.compose.ui.graphics.Brush.horizontalGradient(
                                            listOf(Color(start.toInt()), Color(end.toInt()))
                                        )
                                    )
                                    .border(1.dp, if (sel) ApexThemeTokens.current.primary else ApexThemeTokens.current.border, RoundedCornerShape(8.dp))
                                    .clickable { onGradientChange(start to end) }
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    label,
                                    color = ApexThemeTokens.current.textPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                    style = androidx.compose.ui.text.TextStyle(
                                        shadow = Shadow(color = Color.Black, offset = Offset(1f, 1f), blurRadius = 3f)
                                    )
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                    }
                    }
                    item {
                        TextFeatureCard("Text Layer") {
                // Quick Duplicate and Delete Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(ApexThemeTokens.current.bgElevated)
                            .border(1.dp, ApexThemeTokens.current.border, RoundedCornerShape(8.dp))
                            .clickable { onDuplicate(selected.id) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.ContentCopy, null, tint = ApexThemeTokens.current.primary, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Duplicate", color = ApexThemeTokens.current.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(ApexPalette.Danger.copy(alpha = 0.15f))
                            .border(1.dp, ApexPalette.Danger, RoundedCornerShape(8.dp))
                            .clickable { onDelete(selected.id) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Delete, null, tint = ApexPalette.Danger, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Delete", color = ApexPalette.Danger, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                        }
                    }
                }
              }
            }

            TextPanelTab.ANIMATION -> {
              if (selected != null) {
                // Candidate being previewed on the canvas, or the
                // saved animation when nothing is previewing. Every
                // control below edits the candidate; Apply writes it.
                val animCandidate = animPreview ?: TextAnimationAssist.candidateOf(selected)
                val animSegmentMs = TextAnimationAssist.segmentMs(selected, timelineDurationMs)
                val animSuggestion = remember(selected.id, selected.presetId, selected.captionStyleId, selected.text, animSegmentMs) {
                    TextAnimationAssist.suggest(selected, animSegmentMs)
                }
                val animOverBudget = TextAnimationAssist.fitToSegment(animCandidate, animSegmentMs) != animCandidate
                TextAnimCataloguePanel(
                    previewText = selected.text,
                    onPreview = { preset, params ->
                        onPreviewAnimation(
                            TextAnimationAssist.Candidate(
                                introType = preset.intro,
                                outroType = preset.outro,
                                introDurationMs = params.durationMs,
                                outroDurationMs = params.durationMs,
                                staggerMode = preset.stagger.name,
                                staggerAmount = params.intensity,
                                intensity = params.intensity,
                                direction = params.direction
                            )
                        )
                    },
                    onApply = { preset, params ->
                        onPreviewAnimation(
                            TextAnimationAssist.Candidate(
                                introType = preset.intro, outroType = preset.outro,
                                introDurationMs = params.durationMs, outroDurationMs = params.durationMs,
                                staggerMode = preset.stagger.name, staggerAmount = params.intensity,
                                intensity = params.intensity,
                                direction = params.direction
                            )
                        )
                        onApplyAnimPreview()
                    }
                )
                Spacer(Modifier.height(10.dp))
                TextFeatureCard("Text Wave — snake letters") {
                    Text(
                        "Har letter lehar ki tarah upar neeche hoga (sirf English letters; Urdu/emoji par text seedha rahega). Wave band karne ke liye panel ka close button dabao.",
                        color = ApexThemeTokens.current.textSecondary,
                        fontSize = 10.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    TextWavePanel(
                        initial = com.apexstudio.app.data.text.TextWaveSettings(
                            selected.waveAmplitudePx, selected.waveFrequency,
                            selected.wavePhase, selected.waveSpeed
                        ),
                        previewText = selected.text,
                        onChange = { onWaveChange(it, true) },
                        onClose = {
                            onWaveChange(
                                com.apexstudio.app.data.text.TextWaveSettings(
                                    selected.waveAmplitudePx, selected.waveFrequency,
                                    selected.wavePhase, selected.waveSpeed
                                ), false
                            )
                        }
                    )
                }
                Spacer(Modifier.height(10.dp))
                TextFeatureCard("Animation Assist") {
                    Text(
                        "Fixed-rule suggestion for this text — not AI. " +
                            "It previews on your video first; nothing changes until you tap Apply.",
                        color = ApexThemeTokens.current.textSecondary,
                        fontSize = 10.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${animSuggestion.candidate.introType} → ${animSuggestion.candidate.outroType}" +
                            " · ${(animSuggestion.candidate.introDurationMs / 1000f).let { String.format("%.1fs", it) }}" +
                            " in / ${(animSuggestion.candidate.outroDurationMs / 1000f).let { String.format("%.1fs", it) }} out",
                        color = ApexThemeTokens.current.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        animSuggestion.reason +
                            " · fitted to your ${String.format("%.1fs", animSegmentMs / 1000f)} text segment.",
                        color = ApexThemeTokens.current.textSecondary,
                        fontSize = 10.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(ApexThemeTokens.current.primary)
                                .clickable { onAnimationAssist() }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                "Preview suggestion",
                                color = ApexThemeTokens.current.bgDeep,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (animOverBudget) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ApexThemeTokens.current.bgElevated)
                                    .border(1.dp, ApexThemeTokens.current.border, RoundedCornerShape(8.dp))
                                    .clickable {
                                        onPreviewAnimation(
                                            TextAnimationAssist.fitToSegment(animCandidate, animSegmentMs)
                                        )
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    "Fit timing to segment",
                                    color = ApexThemeTokens.current.primary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    if (animOverBudget) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Current in + out is long for this segment — the readable hold gets squeezed.",
                            color = ApexThemeTokens.current.textSecondary,
                            fontSize = 10.sp
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(end = 4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {

                    item {
                        TextFeatureCard("Preview & Intro") {
                        if (enableAnimationPreview) {
                        // --- Live intro → hold → outro demo of the
                    // CANDIDATE (previewing or saved), driven by the
                    // same TextAnimEngine + cycle the canvas preview
                    // and the export bake use. Durations are the real
                    // slider values — no silent clamping. ---
                    val demoDensity = LocalDensity.current
                    val demoCycleMs = TextAnimationAssist.cycleMs(animCandidate)
                    val demoOverlay = remember(selected, animCandidate) {
                        TextAnimationAssist.previewOverlayAt(
                            selected, animCandidate, phaseMs = 0L, anchorTimeMs = 0L
                        )
                    }
                    val demoTransition = rememberInfiniteTransition(label = "text_anim_demo")
                    val demoTimeMs by demoTransition.animateFloat(
                        initialValue = 0f,
                        targetValue = demoCycleMs.toFloat(),
                        animationSpec = infiniteRepeatable(
                            animation = tween(
                                durationMillis = demoCycleMs.toInt(),
                                easing = LinearEasing
                            ),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "demo_time"
                    )
                    val demoState = TextAnimEngine.compute(demoOverlay, demoTimeMs.toLong())
                    val demoText = demoState.charsToShow
                        ?.let { demoOverlay.text.take(it.coerceIn(0, demoOverlay.text.length)) }
                        ?: demoOverlay.text
                    val demoFont = rememberTextFontFamily(selected.fontFamily, selected.isBold, selected.isItalic)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(92.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ApexThemeTokens.current.bgDeep)
                            .border(1.dp, ApexThemeTokens.current.primary.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (animPreview != null) "PREVIEWING ON VIDEO" else "LIVE PREVIEW",
                                    color = ApexThemeTokens.current.primary,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp
                                )
                                Text(
                                    text = "${animCandidate.introType} → ${animCandidate.outroType}",
                                    color = ApexThemeTokens.current.textPrimary.copy(alpha = 0.7f),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            Box(
                                modifier = Modifier
                                    .graphicsLayer {
                                        alpha = demoState.alpha
                                        rotationX = demoState.rotXDeg
                                        rotationY = demoState.rotYDeg
                                        rotationZ = demoState.rotZDeg
                                        scaleX = demoState.scaleX
                                        scaleY = demoState.scaleY
                                        translationY = demoState.transYFrac * with(demoDensity) { 92.dp.toPx() }
                                        cameraDistance = 16f * demoDensity.density
                                        shadowElevation = 8f
                                    }
                                    .then(
                                        if (demoState.blurFrac > 0f && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                                            Modifier.blur(with(demoDensity) { (demoState.blurFrac * 92.dp.toPx()).toDp() })
                                        } else Modifier
                                    )
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (selected.bgArgb != null) Color(selected.bgArgb.toInt())
                                        else ApexThemeTokens.current.bgElevated
                                    )
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = demoText.ifBlank { "TITLE DEMO" },
                                    color = Color(selected.colorArgb.toInt()),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = demoFont
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            }
                        }
                        } else {
                            Text(
                                "Live preview paused",
                                color = ApexThemeTokens.current.textSecondary,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }

                    if (animPreview != null) {
                        // Preview == saved means Apply already happened
                        // and this is the confirmation replay loop.
                        val animAlreadyApplied =
                            animPreview == TextAnimationAssist.candidateOf(selected)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ApexThemeTokens.current.primary)
                                    .clickable {
                                        if (animAlreadyApplied) onCancelAnimPreview()
                                        else onApplyAnimPreview()
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (animAlreadyApplied) "Animation applied — Done"
                                    else "Apply animation",
                                    color = ApexThemeTokens.current.bgDeep,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ApexThemeTokens.current.bgElevated)
                                    .border(1.dp, ApexThemeTokens.current.border, RoundedCornerShape(8.dp))
                                    .clickable { onCancelAnimPreview() }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    "Cancel",
                                    color = ApexThemeTokens.current.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Text(
                            if (animAlreadyApplied)
                                "Playing on your video so you can see it. It is already applied."
                            else
                                "Previewing on your video — your project is unchanged until you tap Apply.",
                            color = ApexThemeTokens.current.textSecondary,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }

                    // Intro duration slider (loop period for loop intros)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (animCandidate.isLoop) "Loop period" else "Intro duration",
                            color = ApexThemeTokens.current.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.width(88.dp)
                        )
                        // For loop intros the slider controls the
                        // period directly (label, position and
                        // readout all agree); the stored duration
                        // is derived from it.
                        Slider(
                            value = if (animCandidate.isLoop) {
                                (TextAnimationAssist.loopPeriodMs(animCandidate) / 1000f)
                                    .coerceIn(0.2f, 3.75f)
                            } else {
                                (animCandidate.introDurationMs / 1000f).coerceIn(0.2f, 2.5f)
                            },
                            onValueChange = { seconds ->
                                val ms = (seconds * 1000L).toLong()
                                onPreviewAnimation(
                                    animCandidate.copy(
                                        introDurationMs = if (animCandidate.isLoop) {
                                            TextAnimationAssist.introDurationForLoopPeriod(animCandidate, ms)
                                        } else ms
                                    )
                                )
                            },
                            valueRange = if (animCandidate.isLoop) 0.2f..3.75f else 0.2f..2.5f,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = ApexThemeTokens.current.primary,
                                activeTrackColor = ApexThemeTokens.current.primary,
                                inactiveTrackColor = ApexThemeTokens.current.bgElevated
                            )
                        )
                        Text(
                            String.format(
                                "%.1fs",
                                (if (animCandidate.isLoop) TextAnimationAssist.loopPeriodMs(animCandidate)
                                else animCandidate.introDurationMs) / 1000f
                            ),
                            color = ApexThemeTokens.current.primary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }

                    Text(
                        "Intro (entrance)",
                        color = ApexThemeTokens.current.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Tap to preview it looping on your video, then Apply.",
                        color = ApexThemeTokens.current.textSecondary,
                        fontSize = 10.sp
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        items(TEXT_ANIMATIONS, key = { it.id }) { opt ->
                            val isSel = animCandidate.introType == opt.id
                            AnimationOptionRow(
                                opt = opt,
                                isSelected = isSel,
                                onClick = { onPreviewAnimation(animCandidate.copy(introType = opt.id)) },
                                modifier = Modifier.width(190.dp)
                            )
                        }
                    }

                    }
                    }
                    item {
                        TextFeatureCard("Outro") {
                        // Outro duration slider
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Outro duration",
                            color = ApexThemeTokens.current.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.width(88.dp)
                        )
                        Slider(
                            value = (animCandidate.outroDurationMs / 1000f).coerceIn(0.15f, 2.5f),
                            onValueChange = { onPreviewAnimation(animCandidate.copy(outroDurationMs = (it * 1000L).toLong())) },
                            valueRange = 0.15f..2.5f,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = ApexThemeTokens.current.primary,
                                activeTrackColor = ApexThemeTokens.current.primary,
                                inactiveTrackColor = ApexThemeTokens.current.bgElevated
                            )
                        )
                        Text(
                            String.format("%.1fs", animCandidate.outroDurationMs / 1000f),
                            color = ApexThemeTokens.current.primary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }

                    Text(
                        "Outro (exit)",
                        color = ApexThemeTokens.current.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        items(TEXT_OUTRO_ANIMATIONS, key = { it.id }) { opt ->
                            val isSel = animCandidate.outroType.equals(opt.id, ignoreCase = true)
                            AnimationOptionRow(
                                opt = opt,
                                isSelected = isSel,
                                onClick = { onPreviewAnimation(animCandidate.copy(outroType = opt.id)) },
                                modifier = Modifier.width(190.dp)
                            )
                        }
                    }
                        }
                    }
                }
              }
            }

            TextPanelTab.PRESETS -> {
                // Templates: category chips + 4-column thumbnail grid.
                // Tiles render the template definition itself (font,
                // colours, pill) so the preview is design-accurate.
                Text(
                    "Text templates  ·  tap to apply",
                    color = ApexThemeTokens.current.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Your words and timing stay — only the look changes.",
                    color = ApexThemeTokens.current.textSecondary,
                    fontSize = 10.sp
                )
                Spacer(Modifier.height(6.dp))
                // Featured: the 28 Texts presets (same catalogue the
                // Mega Pack Texts category applies), design-accurate.
                Text(
                    "Featured text styles  ·  ${TextStyleGallery.styles.size}",
                    color = ApexThemeTokens.current.textSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().testTag("text-featured-styles")
                ) {
                    items(TextStyleGallery.styles, key = { it.id }) { style ->
                        TextStyleSampleCard(
                            preset = style,
                            isSelected = selected?.presetId == style.id,
                            tag = "text-featured-${style.id}",
                            onClick = { onApplyStyleGallery(style) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth().testTag("text-template-categories")
                ) {
                    items(listOf("All") + TextPresetEngine.categories, key = { it }) { cat ->
                        val isSel = cat == selectedCategory
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isSel) ApexThemeTokens.current.primary else ApexThemeTokens.current.bgElevated)
                                .border(1.dp, if (isSel) ApexThemeTokens.current.primary else ApexThemeTokens.current.border, RoundedCornerShape(14.dp))
                                .clickable { selectedCategory = cat }
                                .testTag("text-template-category-$cat")
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                cat,
                                color = if (isSel) ApexThemeTokens.current.bgDeep else ApexThemeTokens.current.textSecondary,
                                fontSize = 10.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                val categoryPresets = if (selectedCategory == "All") {
                    TextPresetEngine.presets
                } else {
                    TextPresetEngine.getPresetsForCategory(selectedCategory)
                }
                androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                    columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(4),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.fillMaxWidth().height(248.dp).testTag("text-template-grid")
                ) {
                    items(categoryPresets.size, key = { categoryPresets[it].id }) { index ->
                        val preset = categoryPresets[index]
                        TextPresetSampleCard(
                            preset = preset,
                            isSelected = selected?.presetId == preset.id,
                            tag = "text-preset-${preset.id}",
                            onClick = { onApplyPreset(preset) }
                        )
                    }
                }
                // MEGA TEXT STUDIO: the 816-preset renderer-backed library
                // (previously unreachable dead code) — section chips +
                // design-accurate sample grid, same apply semantics as
                // every other preset: your words and timing stay.
                Spacer(Modifier.height(10.dp))
                Text(
                    "Mega Text Studio  ·  ${ApexMegaTextStudio.totalCount} looks",
                    color = ApexThemeTokens.current.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "6 sections · real fonts, colours, gradients, pills and motions — preview = export.",
                    color = ApexThemeTokens.current.textSecondary,
                    fontSize = 10.sp
                )
                Spacer(Modifier.height(4.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth().testTag("text-mega-sections")
                ) {
                    val counts = ApexMegaTextStudio.countsBySection()
                    val chips: List<Pair<String, MegaTextSection?>> =
                        listOf("All (${ApexMegaTextStudio.totalCount})" to null) +
                            MegaTextSection.entries.map { sec -> "${sec.label} (${counts[sec] ?: 0})" to sec }
                    items(chips, key = { it.first }) { (label, sec) ->
                        val isSel = sec == selectedMegaSection
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isSel) ApexThemeTokens.current.primary else ApexThemeTokens.current.bgElevated)
                                .border(1.dp, if (isSel) ApexThemeTokens.current.primary else ApexThemeTokens.current.border, RoundedCornerShape(14.dp))
                                .clickable { selectedMegaSection = sec }
                                .testTag("text-mega-section-${sec?.id ?: "all"}")
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                label,
                                color = if (isSel) ApexThemeTokens.current.bgDeep else ApexThemeTokens.current.textSecondary,
                                fontSize = 10.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                val megaPresets = selectedMegaSection?.let { ApexMegaTextStudio.bySection(it) }
                    ?: ApexMegaTextStudio.all
                androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                    columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(4),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.fillMaxWidth().height(248.dp).testTag("text-mega-grid")
                ) {
                    items(megaPresets.size, key = { megaPresets[it].id }) { index ->
                        val preset = megaPresets[index]
                        MegaTextSampleCard(
                            preset = preset,
                            isSelected = selected?.presetId == preset.id,
                            tag = "text-mega-${preset.id}",
                            onClick = { onApplyMegaPreset(preset) }
                        )
                    }
                }
                // READY-MADE TITLES: the 220-pack Templates/Intros/Outros
                // library (previously dead code). Tap = restyle the selected
                // text in place (words kept) or add a new editable title at
                // the playhead; the panel closes so the result is visible.
                Spacer(Modifier.height(10.dp))
                Text(
                    "Ready-made titles  ·  ${TextTemplateCatalog.allPacks.size} packs",
                    color = ApexThemeTokens.current.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Templates, intros & outros with real fonts, gradients and animations — fully editable.",
                    color = ApexThemeTokens.current.textSecondary,
                    fontSize = 10.sp
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth().testTag("text-title-kind-chips")
                ) {
                    listOf(
                        Triple("Templates (${TextTemplateCatalog.templates.size})", TextPackKind.TEMPLATE, "template"),
                        Triple("Intros (${TextTemplateCatalog.intros.size})", TextPackKind.INTRO, "intro"),
                        Triple("Outros (${TextTemplateCatalog.outros.size})", TextPackKind.OUTRO, "outro")
                    ).forEach { (label, kind, tagId) ->
                        val isSel = kind == titlePackKind
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isSel) ApexThemeTokens.current.primary else ApexThemeTokens.current.bgElevated)
                                .border(1.dp, if (isSel) ApexThemeTokens.current.primary else ApexThemeTokens.current.border, RoundedCornerShape(14.dp))
                                .clickable { titlePackKind = kind; titleTemplateError = null }
                                .testTag("text-title-kind-$tagId")
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                label,
                                color = if (isSel) ApexThemeTokens.current.bgDeep else ApexThemeTokens.current.textSecondary,
                                fontSize = 10.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                val titleItems = when (titlePackKind) {
                    TextPackKind.TEMPLATE -> TextTemplateCatalog.templates
                    TextPackKind.INTRO -> TextTemplateCatalog.intros
                    TextPackKind.OUTRO -> TextTemplateCatalog.outros
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.fillMaxWidth().testTag("text-title-packs")
                ) {
                    items(titleItems, key = { it.id }) { item ->
                        TextTemplateSampleCard(
                            item = item,
                            tag = "text-title-${item.id}",
                            onClick = {
                                val result = onApplyTextTemplate(item)
                                titleTemplateError = result
                                if (result == null) onClose()
                            }
                        )
                    }
                }
                titleTemplateError?.let { err ->
                    Text(err, color = Color(0xFFFF6B6B), fontSize = 10.sp)
                }
                // INTEGRATION POINT (animated banner pack lane, PR
                // #404 at time of writing): when the banner pack
                // merges, its browser entry belongs here under the
                // template grid; the 28 Texts presets are the
                // Featured row above and also stay in Mega Pack.
            }

            TextPanelTab.EFFECTS -> {
                Text(
                    "Text FX styles  ·  tap to apply a full look",
                    color = ApexThemeTokens.current.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Font, stroke, shadow, glow and pill in one tap — your words and timing stay.",
                    color = ApexThemeTokens.current.textSecondary,
                    fontSize = 10.sp
                )
                Spacer(Modifier.height(5.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().testTag("text-style-gallery")
                ) {
                    items(TextStyleGallery.styles, key = { it.id }) { style ->
                        TextStyleSampleCard(
                            preset = style,
                            isSelected = selected?.presetId == style.id,
                            tag = "text-style-${style.id}",
                            onClick = { onApplyStyleGallery(style) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Style samples  ·  ${TextDesignMotionPack.presets.size} looks + motion",
                    color = ApexThemeTokens.current.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Tap a preview to keep your words and apply its style + animation.",
                    color = ApexThemeTokens.current.textSecondary,
                    fontSize = 10.sp
                )
                Spacer(Modifier.height(5.dp))
                OutlinedTextField(
                    value = designMotionQuery,
                    onValueChange = { designMotionQuery = it },
                    singleLine = true,
                    placeholder = { Text("Search design or motion", color = ApexThemeTokens.current.textTertiary) },
                    textStyle = androidx.compose.ui.text.TextStyle(color = ApexThemeTokens.current.textPrimary, fontSize = 12.sp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ApexThemeTokens.current.primary,
                        unfocusedBorderColor = ApexThemeTokens.current.border,
                        focusedContainerColor = ApexThemeTokens.current.bgElevated,
                        unfocusedContainerColor = ApexThemeTokens.current.bgElevated,
                        cursorColor = ApexThemeTokens.current.primary
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("text-design-motion-search")
                )
                val matchingDesignMotions = TextDesignMotionPack.search(designMotionQuery)
                Text("Swipe samples sideways to browse; tap a preview to apply it.",
                    color = ApexThemeTokens.current.textTertiary, fontSize = 9.sp)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.fillMaxWidth().height(76.dp).testTag("text-design-motion-results")
                ) {
                    items(matchingDesignMotions, key = { it.id }) { preset ->
                        val current = selected?.presetId == preset.id
                        TextDesignMotionSampleCard(preset, current, "text-design-motion-${preset.id}") {
                            onApplyDesignMotion(preset)
                        }
                    }
                }
                if (matchingDesignMotions.isEmpty()) {
                    Text("No matching text combinations", color = ApexThemeTokens.current.textTertiary, fontSize = 10.sp)
                }
                Spacer(Modifier.height(8.dp))
                // CAPCUT STYLE + MOTION: the 280-combo studio (previously
                // dead code) — real design + engine-verified animation in
                // one tap; words and timing stay untouched.
                Text(
                    "CapCut Style + Motion  ·  ${CapCutTextMotionStudio.presets.size} combos",
                    color = ApexThemeTokens.current.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "14 HD designs × 20 real animations — tap to restyle the selected text.",
                    color = ApexThemeTokens.current.textSecondary,
                    fontSize = 10.sp
                )
                Spacer(Modifier.height(5.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.fillMaxWidth().height(76.dp).testTag("text-capcut-motion-studio")
                ) {
                    items(CapCutTextMotionStudio.presets, key = { it.id }) { preset ->
                        CapCutMotionSampleCard(
                            preset = preset,
                            isSelected = selected?.presetId == preset.id,
                            tag = "text-capcut-motion-${preset.id}",
                            onClick = { onApplyCapCutMotion(preset) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            TextPanelTab.BUBBLES -> {
                Text(
                    "Speech & thought bubbles  ·  tap to apply",
                    color = ApexThemeTokens.current.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Your words wrap inside the bubble, on the video and in the export.",
                    color = ApexThemeTokens.current.textSecondary,
                    fontSize = 10.sp
                )
                Spacer(Modifier.height(6.dp))
                if (selected?.bubbleShape == null) {
                    Text(
                        "No bubble applied yet — tap one below, then choose its tail direction here.",
                        color = ApexThemeTokens.current.textTertiary,
                        fontSize = 10.sp
                    )
                    Spacer(Modifier.height(6.dp))
                }
                if (selected?.bubbleShape != null) {
                    Text(
                        "Tail direction",
                        color = ApexThemeTokens.current.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(com.apexstudio.app.data.text.TextBubble.Tail.entries, key = { it.id }) { tail ->
                            val isSel = selected.bubbleTail == tail.id
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isSel) ApexThemeTokens.current.primary else ApexThemeTokens.current.bgElevated)
                                    .border(1.dp, if (isSel) ApexThemeTokens.current.primary else ApexThemeTokens.current.border, RoundedCornerShape(14.dp))
                                    .clickable { onBubbleTail(tail.id) }
                                    .testTag("text-bubble-tail-${tail.id}")
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    tail.label,
                                    color = if (isSel) ApexThemeTokens.current.bgDeep else ApexThemeTokens.current.textSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                        item {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(ApexThemeTokens.current.bgElevated)
                                    .border(1.dp, ApexThemeTokens.current.border, RoundedCornerShape(14.dp))
                                    .clickable { onClearBubble() }
                                    .testTag("text-bubble-remove")
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    "Remove bubble",
                                    color = ApexThemeTokens.current.textSecondary,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                    columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.fillMaxWidth().height(248.dp).testTag("text-bubble-grid")
                ) {
                    val catalogue = com.apexstudio.app.data.text.TextBubble.catalogue
                    items(catalogue.size, key = { catalogue[it].id }) { index ->
                        val template = catalogue[index]
                        val isSel = selected?.bubbleShape == template.shape.id &&
                            selected.bubbleColorArgb == template.theme.fillArgb
                        BubbleSampleCard(
                            template = template,
                            sampleText = selected?.text?.ifBlank { "Hi!" } ?: "Hi!",
                            isSelected = isSel,
                            onClick = { onApplyBubble(template) }
                        )
                    }
                }
            }

            TextPanelTab.SAVED_PRESETS -> {
                SavedPresetsTab(
                    selected = selected,
                    onApplySavedPreset = onApplySavedPreset
                )
            }

            // PACK returns earlier in the scroll column; branch kept for exhaustiveness.
            TextPanelTab.PACK -> Unit
            TextPanelTab.CAPTIONS -> {
                AutoCaptionsTab(
                    captionUiState = captionUiState,
                    onAutoCaptions = onAutoCaptions,
                    onClearCaptions = onClearCaptions,
                    onImportSubtitles = onImportSubtitles,
                    onExportSubtitles = onExportSubtitles,
                    onSubtitleError = onSubtitleError,
                    onLanguageChange = onCaptionLanguageChange,
                    onTimingChange = onCaptionTimingChange,
                    onCancelCaptions = onCancelCaptions,
                    hasAutoCaptions = hasAutoCaptions,
                    captionStyleId = captionStyleId,
                    onCaptionStyleChange = onCaptionStyleChange,
                    onCaptionStyleApply = onCaptionStyleApply,
                    fillerWords = fillerWords,
                    onFillerWordsChange = updateFillerWords,
                    fillerReviewState = fillerReviewState,
                    onReviewFillers = { onReviewFillers(fillerWords) },
                    onFillerSelected = onFillerSelected,
                    onApplyFillerRemoval = onApplyFillerRemoval,
                    onCloseFillerReview = onCloseFillerReview,
                captionTranslateUiState = captionTranslateUiState,
                onCaptionTranslateSourceChange = onCaptionTranslateSourceChange,
                onCaptionTranslateTargetChange = onCaptionTranslateTargetChange,
                onTranslateCaptions = onTranslateCaptions,
                onConfirmCaptionDownload = onConfirmCaptionDownload,
                onCancelCaptionTranslation = onCancelCaptionTranslation,
                onClearTranslatedCaptions = onClearTranslatedCaptions,
                translatedCaptionLanguage = translatedCaptionLanguage,
                onToggleRomanUrdu = onToggleRomanUrdu,
                onUrduFontSizeChange = onUrduFontSizeChange,
                onUrduTextColorChange = onUrduTextColorChange,
                onUrduHighlightColorChange = onUrduHighlightColorChange,
                onUrduPositionChange = onUrduPositionChange,
                onOpenManualLyrics = onOpenManualLyrics,
                onCloseManualLyrics = onCloseManualLyrics,
                onApplyManualLyrics = onApplyManualLyrics
                )
            }
            }
        }
    }
}

/** Labelled slider row used by the per-property style controls. */
@Composable
private fun StyleSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    format: String,
    onChange: (Float) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            label,
            color = ApexThemeTokens.current.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(104.dp)
        )
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(
                thumbColor = ApexThemeTokens.current.primary,
                activeTrackColor = ApexThemeTokens.current.primary,
                inactiveTrackColor = ApexThemeTokens.current.bgElevated
            )
        )
        Text(
            String.format(format, value),
            color = ApexThemeTokens.current.primary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 6.dp).width(40.dp)
        )
    }
}

/**
 * Faithful live tile for a [TextStylePreset]: the pill, glow, stroke
 * and shadow are rendered with the same layered technique as the
 * interactive preview, so the tile shows the look that will be baked.
 */
@Composable
private fun TextStyleSampleCard(
    preset: TextStylePreset,
    isSelected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val fontFamily = rememberTextFontFamily(preset.fontFamily, preset.isBold, preset.isItalic)
    val density = LocalDensity.current
    val tileHeightPx = with(density) { 64.dp.toPx() }
    val (sdx, sdy) = TextStyleMath.shadowOffsetPx(tileHeightPx, preset.shadowAngleDeg, preset.shadowDistanceScale)
    val shadow = preset.shadowColorArgb?.let {
        Shadow(
            color = Color(it.toInt()).copy(alpha = Color(it.toInt()).alpha * preset.shadowOpacity.coerceIn(0f, 1f)),
            offset = Offset(sdx, sdy),
            blurRadius = TextStyleMath.shadowRadiusPx(tileHeightPx, preset.shadowBlurScale)
        )
    }
    val gradientBrush = run {
        val st = preset.gradientStartArgb
        val en = preset.gradientEndArgb
        if (st != null && en != null) Brush.verticalGradient(listOf(Color(st.toInt()), Color(en.toInt()))) else null
    }
    Column(
        modifier = Modifier.width(104.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .width(104.dp)
                .height(64.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(Color(0xFF1C2433))
                .border(1.5.dp, if (isSelected) ApexThemeTokens.current.primary else ApexThemeTokens.current.border, RoundedCornerShape(9.dp))
                .clickable(onClick = onClick)
                .testTag(tag)
                .semantics {
                    this.selected = isSelected
                    contentDescription = "${preset.name} style; tap to apply this style"
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp * preset.bgCornerRadiusScale.coerceIn(0f, 3f)))
                    .background(
                        preset.bgArgb?.let {
                            Color(it.toInt()).copy(alpha = Color(it.toInt()).alpha * preset.bgOpacity.coerceIn(0f, 1f))
                        } ?: Color.Transparent
                    )
                    .padding(
                        horizontal = 12.dp * preset.bgPaddingScale.coerceIn(0f, 3f),
                        vertical = 6.dp * preset.bgPaddingScale.coerceIn(0f, 3f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                preset.glowColorArgb?.let { gc ->
                    Text(
                        "Aa",
                        color = Color(gc.toInt()),
                        fontSize = 24.sp,
                        fontWeight = if (preset.isBold) FontWeight.Bold else FontWeight.Normal,
                        fontFamily = fontFamily,
                        modifier = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                            Modifier.blur(with(density) { TextStyleMath.glowRadiusPx(tileHeightPx, preset.glowBlurScale).toDp() })
                        } else Modifier
                    )
                }
                preset.strokeColorArgb?.let { sc ->
                    Text(
                        "Aa",
                        fontSize = 24.sp,
                        fontWeight = if (preset.isBold) FontWeight.Bold else FontWeight.Normal,
                        fontStyle = if (preset.isItalic) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal,
                        fontFamily = fontFamily,
                        style = androidx.compose.ui.text.TextStyle(
                            color = Color(sc.toInt()),
                            drawStyle = Stroke(width = TextStyleMath.strokeWidthPx(tileHeightPx, preset.strokeWidthScale))
                        )
                    )
                }
                Text(
                    "Aa",
                    color = if (gradientBrush == null) Color(preset.colorArgb.toInt()) else Color.Unspecified,
                    fontSize = 24.sp,
                    fontWeight = if (preset.isBold) FontWeight.Bold else FontWeight.Normal,
                    fontStyle = if (preset.isItalic) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal,
                    fontFamily = fontFamily,
                    style = androidx.compose.ui.text.TextStyle(
                        brush = gradientBrush,
                        shadow = shadow,
                        letterSpacing = preset.letterSpacingEm.sp
                    )
                )
            }
        }
        Text(
            preset.name,
            color = ApexThemeTokens.current.textSecondary,
            fontSize = 8.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TextPresetSampleCard(
    preset: TextPreset,
    isSelected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val fontFamily = rememberTextFontFamily(preset.fontFamily, preset.isBold, preset.isItalic)
    val cardBackground = preset.bgArgb?.let { Color(it.toInt()) } ?: Color(0xFF1C2433)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(62.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(cardBackground)
            .border(1.5.dp, if (isSelected) ApexThemeTokens.current.primary else ApexThemeTokens.current.border, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
            .semantics {
                this.selected = isSelected
                contentDescription = "${preset.name} preview; tap to apply this style"
            }
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        val gradBrush = if (preset.gradientStartArgb != null && preset.gradientEndArgb != null) {
            Brush.verticalGradient(
                listOf(Color(preset.gradientStartArgb.toInt()), Color(preset.gradientEndArgb.toInt()))
            )
        } else null
        val previewShadow = preset.glowColorArgb?.let {
            Shadow(color = Color(it.toInt()), offset = Offset.Zero, blurRadius = 12f)
        } ?: preset.shadowColorArgb?.let {
            Shadow(color = Color(it.toInt()), offset = Offset(1f, 2f), blurRadius = 4f)
        }
        Text(
            "Your title",
            color = if (gradBrush == null) Color(preset.colorArgb.toInt()) else Color.Unspecified,
            fontSize = (13f * preset.sizeScale.coerceIn(0.8f, 1.2f)).sp,
            fontWeight = if (preset.isBold) FontWeight.Bold else FontWeight.Normal,
            fontStyle = if (preset.isItalic) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal,
            fontFamily = fontFamily,
            style = androidx.compose.ui.text.TextStyle(
                brush = gradBrush,
                shadow = previewShadow,
                letterSpacing = preset.letterSpacingEm.coerceIn(-0.1f, 0.4f).sp
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(preset.name, color = ApexThemeTokens.current.textSecondary, fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TextTemplateSampleCard(
    item: TextTemplateItem,
    tag: String,
    onClick: () -> Unit,
) {
    val fontFamily = rememberTextFontFamily(item.fontFamily, item.isBold, item.isItalic)
    val cardBackground = item.bgArgb?.let { Color(it.toInt()) } ?: Color(0xFF1C2433)
    Column(
        modifier = Modifier.width(112.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .width(112.dp)
                .height(64.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(cardBackground)
                .border(1.5.dp, ApexThemeTokens.current.border, RoundedCornerShape(9.dp))
                .clickable(onClick = onClick)
                .testTag(tag)
                .semantics { contentDescription = "${item.name} title pack; tap to use this title" }
                .padding(horizontal = 6.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            val gradBrush = if (item.gradientStartArgb != null && item.gradientEndArgb != null) {
                Brush.verticalGradient(
                    listOf(Color(item.gradientStartArgb.toInt()), Color(item.gradientEndArgb.toInt()))
                )
            } else null
            val previewShadow = item.glowColorArgb?.let {
                Shadow(color = Color(it.toInt()), offset = Offset.Zero, blurRadius = 12f)
            } ?: item.shadowColorArgb?.let {
                Shadow(color = Color(it.toInt()), offset = Offset(1f, 2f), blurRadius = 4f)
            }
            Text(
                item.defaultText,
                color = if (gradBrush == null) Color(item.colorArgb.toInt()) else Color.Unspecified,
                fontSize = (11f * item.sizeScale.coerceIn(0.8f, 1.2f)).sp,
                fontWeight = if (item.isBold) FontWeight.Bold else FontWeight.Normal,
                fontStyle = if (item.isItalic) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal,
                fontFamily = fontFamily,
                style = androidx.compose.ui.text.TextStyle(
                    brush = gradBrush,
                    shadow = previewShadow,
                    letterSpacing = item.letterSpacingEm.coerceIn(-0.1f, 0.4f).sp
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(item.name, color = ApexThemeTokens.current.textSecondary, fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CapCutMotionSampleCard(
    preset: CapCutTextMotionPreset,
    isSelected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val fontFamily = rememberTextFontFamily(preset.fontFamily, preset.isBold, preset.isItalic)
    val cardBackground = preset.bgArgb?.let { Color(it.toInt()) } ?: Color(0xFF1C2433)
    Column(
        modifier = Modifier.width(112.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .width(112.dp)
                .height(56.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(cardBackground)
                .border(1.5.dp, if (isSelected) ApexThemeTokens.current.primary else ApexThemeTokens.current.border, RoundedCornerShape(9.dp))
                .clickable(onClick = onClick)
                .testTag(tag)
                .semantics {
                    this.selected = isSelected
                    contentDescription = "${preset.name} text style and motion; tap to apply"
                }
                .padding(horizontal = 6.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            val gradBrush = if (preset.gradientStartArgb != null && preset.gradientEndArgb != null) {
                Brush.verticalGradient(
                    listOf(Color(preset.gradientStartArgb.toInt()), Color(preset.gradientEndArgb.toInt()))
                )
            } else null
            val previewShadow = preset.shadowColorArgb?.let {
                Shadow(color = Color(it.toInt()), offset = Offset(1f, 2f), blurRadius = 4f)
            }
            Text(
                "Aa",
                color = if (gradBrush == null) Color(preset.colorArgb.toInt()) else Color.Unspecified,
                fontSize = (15f * preset.sizeScale.coerceIn(0.8f, 1.2f)).sp,
                fontWeight = if (preset.isBold) FontWeight.Bold else FontWeight.Normal,
                fontStyle = if (preset.isItalic) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal,
                fontFamily = fontFamily,
                style = androidx.compose.ui.text.TextStyle(
                    brush = gradBrush,
                    shadow = previewShadow,
                    letterSpacing = preset.letterSpacingEm.coerceIn(-0.1f, 0.4f).sp
                ),
                maxLines = 1
            )
        }
        Text(preset.name, color = ApexThemeTokens.current.textSecondary, fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MegaTextSampleCard(
    preset: MegaTextPreset,
    isSelected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val fontFamily = rememberTextFontFamily(preset.fontFamily, preset.isBold, preset.isItalic)
    val cardBackground = preset.bgArgb?.let { Color(it.toInt()) } ?: Color(0xFF1C2433)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(62.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(cardBackground)
            .border(1.5.dp, if (isSelected) ApexThemeTokens.current.primary else ApexThemeTokens.current.border, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
            .semantics {
                this.selected = isSelected
                contentDescription = "${preset.name} text look; tap to apply this style"
            }
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        val gradBrush = if (preset.gradientStartArgb != null && preset.gradientEndArgb != null) {
            Brush.verticalGradient(
                listOf(Color(preset.gradientStartArgb.toInt()), Color(preset.gradientEndArgb.toInt()))
            )
        } else null
        val previewShadow = preset.glowColorArgb?.let {
            Shadow(color = Color(it.toInt()), offset = Offset.Zero, blurRadius = 12f)
        } ?: preset.shadowColorArgb?.let {
            Shadow(color = Color(it.toInt()), offset = Offset(1f, 2f), blurRadius = 4f)
        }
        Text(
            preset.sampleText?.takeIf { it.isNotBlank() } ?: "Aa",
            color = if (gradBrush == null) Color(preset.colorArgb.toInt()) else Color.Unspecified,
            fontSize = (13f * preset.sizeScale.coerceIn(0.8f, 1.2f)).sp,
            fontWeight = if (preset.isBold) FontWeight.Bold else FontWeight.Normal,
            fontStyle = if (preset.isItalic) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal,
            fontFamily = fontFamily,
            style = androidx.compose.ui.text.TextStyle(
                brush = gradBrush,
                shadow = previewShadow,
                letterSpacing = preset.letterSpacingEm.coerceIn(-0.1f, 0.4f).sp
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(preset.name, color = ApexThemeTokens.current.textSecondary, fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TextDesignMotionSampleCard(
    preset: TextDesignMotionPreset,
    isSelected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val fontFamily = rememberTextFontFamily(preset.fontFamily, preset.isBold, preset.isItalic)
    Column(
        modifier = Modifier
            .width(136.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(9.dp))
            .background(preset.bgArgb?.let { Color(it.toInt()) } ?: ApexThemeTokens.current.bgElevated)
            .border(1.5.dp, if (isSelected) ApexThemeTokens.current.primary else ApexThemeTokens.current.border, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
            .semantics {
                this.selected = isSelected
                contentDescription = "${preset.designName} style with ${preset.motionName} motion; tap to apply"
            }
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            "Your title",
            color = Color(preset.colorArgb.toInt()),
            fontSize = (14f * preset.sizeScale.coerceIn(0.8f, 1.2f)).sp,
            fontWeight = if (preset.isBold) FontWeight.Bold else FontWeight.Normal,
            fontStyle = if (preset.isItalic) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal,
            fontFamily = fontFamily,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text("${preset.designName} · ${preset.motionName}", color = ApexThemeTokens.current.textSecondary, fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TextFeatureCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .width(300.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(ApexThemeTokens.current.bgElevated)
            .border(1.dp, ApexThemeTokens.current.border, RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(title, color = ApexThemeTokens.current.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        content()
    }
}


@Composable
private fun AnimationOptionRow(
    opt: TextAnimationOption,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (isSelected) ApexThemeTokens.current.primary.copy(alpha = 0.18f)
                else ApexThemeTokens.current.bgElevated
            )
            .border(
                1.dp,
                if (isSelected) ApexThemeTokens.current.primary else ApexThemeTokens.current.border,
                RoundedCornerShape(10.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    opt.label,
                    color = if (isSelected) ApexThemeTokens.current.primary else ApexThemeTokens.current.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    opt.desc,
                    color = ApexThemeTokens.current.textTertiary,
                    fontSize = 10.sp
                )
            }
            if (isSelected) {
                Icon(
                    Icons.Default.Check, null,
                    tint = ApexThemeTokens.current.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

private fun textColors(): List<Long> = listOf(
    0xFFFFFFFFL, 0xFFFFC400L, 0xFF00E5FFL, 0xFFFF2D55L,
    0xFF00C853L, 0xFF7C4DFFL, 0xFFFF6D00L, 0xFF00B0FFL,
    0xFFFF4081L, 0xFF18FFFFL, 0xFFEEEEEEL, 0xFF0A0E1AL
)

private fun pillOptions(): List<Pair<String, Long?>> = listOf(
    "None" to null,
    "Black Glass" to 0xB3000000L,
    "Solid Black" to 0xFF000000L,
    "Yellow" to 0xCCFFC400L,
    "Cyan" to 0xB300E5FFL,
    "Red" to 0xCCE11D48L,
    "White" to 0xE6FFFFFFL
)

/**
 * Subtitle files: import SRT / WebVTT / ASS as the caption track, or
 * export the current captions back to a file. Import replaces the
 * caption track (undoable in the editor); times are clip times.
 */
@Composable
private fun SubtitleFileSection(
    hasCaptions: Boolean,
    onImportSubtitles: (String) -> Unit,
    onExportSubtitles: (com.apexstudio.app.data.captions.SubtitleFormat) -> String?,
    onSubtitleError: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingExport by remember {
        mutableStateOf<com.apexstudio.app.data.captions.SubtitleFormat?>(null)
    }
    val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val bytes = input.readBytes()
                    require(bytes.size <= 4_000_000) { "file too large" }
                    bytes.toString(Charsets.UTF_8)
                }
            }.getOrNull()
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                if (text != null) onImportSubtitles(text)
                else onSubtitleError("Subtitle file could not be read (missing or over 4 MB)")
            }
        }
    }
    val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val format = pendingExport
        pendingExport = null
        if (uri == null || format == null) return@rememberLauncherForActivityResult
        val text = onExportSubtitles(format)
        if (text == null) {
            onSubtitleError("No captions to export on this clip")
            return@rememberLauncherForActivityResult
        }
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val written = runCatching {
                val stream = context.contentResolver.openOutputStream(uri)
                    ?: error("no output stream")
                stream.use { out -> out.write(text.toByteArray(Charsets.UTF_8)) }
            }.isSuccess
            if (!written) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    onSubtitleError("Subtitle export failed: file could not be written")
                }
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Subtitle file",
            color = ApexThemeTokens.current.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            "Import an .srt, .vtt or .ass file as this clip's captions, or export the current captions. Import replaces the caption track; undo brings the old one back.",
            color = ApexThemeTokens.current.textSecondary,
            fontSize = 11.sp
        )
        OutlinedButton(
            onClick = { importLauncher.launch(arrayOf("*/*")) },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(42.dp).testTag("subtitle-import")
        ) {
            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Import subtitles (SRT / VTT / ASS)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        if (hasCaptions) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    com.apexstudio.app.data.captions.SubtitleFormat.SRT to "captions.srt",
                    com.apexstudio.app.data.captions.SubtitleFormat.VTT to "captions.vtt",
                    com.apexstudio.app.data.captions.SubtitleFormat.ASS to "captions.ass"
                ).forEach { (format, fileName) ->
                    OutlinedButton(
                        onClick = {
                            pendingExport = format
                            exportLauncher.launch(fileName)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(42.dp)
                            .testTag("subtitle-export-${format.name.lowercase()}")
                    ) {
                        Text("Export ${format.name}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

/**
 * Multilingual phrase captions and optional English word timing.
 */
@Composable
private fun AutoCaptionsTab(
    captionUiState: CaptionUiState,
    onAutoCaptions: () -> Unit,
    onClearCaptions: () -> Unit,
    onImportSubtitles: (String) -> Unit = {},
    onExportSubtitles: (com.apexstudio.app.data.captions.SubtitleFormat) -> String? = { null },
    onSubtitleError: (String) -> Unit = {},
    onLanguageChange: (String) -> Unit,
    onTimingChange: (com.apexstudio.app.presentation.viewmodel.CaptionTimingMode) -> Unit,
    onCancelCaptions: () -> Unit,
    hasAutoCaptions: Boolean,
    captionStyleId: String,
    onCaptionStyleChange: (String) -> Unit,
    onCaptionStyleApply: ((styleId: String, applyToAll: Boolean) -> Unit)? = null,
    fillerWords: List<String>,
    onFillerWordsChange: (List<String>) -> Unit,
    fillerReviewState: CaptionFillerReviewState,
    onReviewFillers: () -> Unit,
    onFillerSelected: (String, Boolean) -> Unit,
    onApplyFillerRemoval: () -> Unit,
    onCloseFillerReview: () -> Unit,
    captionTranslateUiState: CaptionTranslateUiState = CaptionTranslateUiState(),
    onCaptionTranslateSourceChange: (String) -> Unit = {},
    onCaptionTranslateTargetChange: (String) -> Unit = {},
    onTranslateCaptions: () -> Unit = {},
    onConfirmCaptionDownload: () -> Unit = {},
    onCancelCaptionTranslation: () -> Unit = {},
    onClearTranslatedCaptions: () -> Unit = {},
    translatedCaptionLanguage: String? = null,
    onToggleRomanUrdu: (Boolean) -> Unit = {},
    onUrduFontSizeChange: (Float) -> Unit = {},
    onUrduTextColorChange: (Long) -> Unit = {},
    onUrduHighlightColorChange: (Long) -> Unit = {},
    onUrduPositionChange: (Float) -> Unit = {},
    onOpenManualLyrics: () -> Unit = {},
    onCloseManualLyrics: () -> Unit = {},
    onApplyManualLyrics: (String) -> Unit = {}
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Explainer card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ApexThemeTokens.current.bgElevated)
                .border(1.dp, ApexThemeTokens.current.border, RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Auto captions",
                    color = ApexThemeTokens.current.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Create editable captions from speech. Urdu and Hindi use phrase timing; English can use optional word timing.",
                    color = ApexThemeTokens.current.textSecondary,
                    fontSize = 11.sp
                )
            }
        }

        // Language selector: Auto (detect) + Prince's languages first.
        val langOptions = listOf(
            WhisperCaptionEngine.LANG_AUTO to "Auto",
            "ur" to "اردو",
            "sd" to "سنڌي",
            "hi" to "हिन्दी",
            "en" to "English"
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Language",
                color = ApexThemeTokens.current.textSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
            langOptions.forEach { (code, label) ->
                val isSel = captionUiState.language == code
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (isSel) ApexThemeTokens.current.primary.copy(alpha = 0.18f)
                            else ApexThemeTokens.current.bgElevated
                        )
                        .border(
                            1.dp,
                            if (isSel) ApexThemeTokens.current.primary else ApexThemeTokens.current.border,
                            RoundedCornerShape(16.dp)
                        )
                        .testTag("caption-language-$code")
                        .clickable { onLanguageChange(code) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        color = if (isSel) ApexThemeTokens.current.primary else ApexThemeTokens.current.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }

        val phase = captionUiState.phase
        val busy = phase == CaptionPhase.TRANSCRIBING
        var newFillerWord by remember { mutableStateOf("") }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(com.apexstudio.app.presentation.viewmodel.CaptionTimingMode.entries.size) { index ->
                val mode = com.apexstudio.app.presentation.viewmodel.CaptionTimingMode.entries[index]
                val englishMode = mode != com.apexstudio.app.presentation.viewmodel.CaptionTimingMode.PHRASE
                val label = when (mode) {
                    com.apexstudio.app.presentation.viewmodel.CaptionTimingMode.PHRASE -> "Phrase timing"
                    com.apexstudio.app.presentation.viewmodel.CaptionTimingMode.ENGLISH_WORDS -> "Word by word · English"
                    com.apexstudio.app.presentation.viewmodel.CaptionTimingMode.ENGLISH_KARAOKE -> "Full-phrase karaoke · English"
                    com.apexstudio.app.presentation.viewmodel.CaptionTimingMode.URDU_KARAOKE -> "Urdu Karaoke (اردو / Roman)"
                }
                val enabled = !busy && when (mode) {
                    com.apexstudio.app.presentation.viewmodel.CaptionTimingMode.PHRASE -> true
                    com.apexstudio.app.presentation.viewmodel.CaptionTimingMode.ENGLISH_WORDS,
                    com.apexstudio.app.presentation.viewmodel.CaptionTimingMode.ENGLISH_KARAOKE -> captionUiState.language == "en"
                    com.apexstudio.app.presentation.viewmodel.CaptionTimingMode.URDU_KARAOKE -> captionUiState.language in setOf("ur", "sd", "hi")
                }
                OutlinedButton(
                    onClick = { onTimingChange(mode) }, enabled = enabled,
                    border = androidx.compose.foundation.BorderStroke(1.dp,
                        if (captionUiState.timingMode == mode) ApexThemeTokens.current.primary else ApexThemeTokens.current.border),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor =
                        if (captionUiState.timingMode == mode) ApexThemeTokens.current.primary else ApexThemeTokens.current.textSecondary)
                ) {
                    Text(label, fontSize = 11.sp)
                }
            }
        }
        if (hasAutoCaptions) {
            var applyStyleToAll by remember { mutableStateOf(true) }
            CaptionStylesGrid(
                selectedStyleId = captionStyleId,
                applyToAll = applyStyleToAll,
                enabled = !busy,
                onSelectStyle = { styleId ->
                    onCaptionStyleApply?.invoke(styleId, applyStyleToAll)
                        ?: onCaptionStyleChange(styleId)
                },
                onApplyToAllChange = { applyStyleToAll = it },
                onResetStyle = {
                    onCaptionStyleApply?.invoke(CaptionStyles.CLASSIC_ID, applyStyleToAll)
                        ?: onCaptionStyleChange(CaptionStyles.CLASSIC_ID)
                },
            )
        }
        val isUrduOrRegional = captionUiState.language in setOf("ur", "sd", "hi") ||
            captionUiState.timingMode == com.apexstudio.app.presentation.viewmodel.CaptionTimingMode.URDU_KARAOKE
        if (isUrduOrRegional) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ApexThemeTokens.current.bgElevated)
                    .border(1.dp, ApexThemeTokens.current.primary.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Urdu Karaoke & Nastaliq",
                        color = ApexThemeTokens.current.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedButton(
                        onClick = onOpenManualLyrics,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(28.dp).testTag("caption-manual-lyrics-trigger")
                    ) {
                        Text("Paste Lyrics", fontSize = 10.sp)
                    }
                }
                Text(
                    "Word-level timing in Nastaliq font (RTL), identical in preview & export. Toggle Roman Urdu for Latin script transliteration.",
                    color = ApexThemeTokens.current.textSecondary,
                    fontSize = 10.sp,
                    modifier = Modifier.testTag("caption-urdu-rtl-hint")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Roman Urdu Transliteration", color = ApexThemeTokens.current.textPrimary, fontSize = 11.sp)
                    Switch(
                        checked = captionUiState.romanUrduEnabled,
                        onCheckedChange = onToggleRomanUrdu,
                        modifier = Modifier.testTag("caption-roman-urdu-switch")
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Font Size", color = ApexThemeTokens.current.textSecondary, fontSize = 10.sp)
                        Text(String.format(java.util.Locale.ROOT, "%.1fx", captionUiState.urduKaraokeFontSize), color = ApexThemeTokens.current.textSecondary, fontSize = 10.sp)
                    }
                    Slider(
                        value = captionUiState.urduKaraokeFontSize,
                        onValueChange = onUrduFontSizeChange,
                        valueRange = 0.5f..1.5f,
                        modifier = Modifier.height(24.dp).testTag("caption-urdu-fontsize-slider")
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Vertical Position", color = ApexThemeTokens.current.textSecondary, fontSize = 10.sp)
                        Text(String.format(java.util.Locale.ROOT, "%d%%", (captionUiState.urduKaraokePositionY * 100).toInt()), color = ApexThemeTokens.current.textSecondary, fontSize = 10.sp)
                    }
                    Slider(
                        value = captionUiState.urduKaraokePositionY,
                        onValueChange = onUrduPositionChange,
                        valueRange = 0.5f..0.95f,
                        modifier = Modifier.height(24.dp).testTag("caption-urdu-position-slider")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Highlight Color", color = ApexThemeTokens.current.textSecondary, fontSize = 10.sp, modifier = Modifier.weight(1f))
                    val highlightColors = listOf(
                        0xFFFFFF00L to "Yellow",
                        0xFF00FFFFL to "Cyan",
                        0xFF34D399L to "Emerald",
                        0xFFFF4081L to "Pink",
                        0xFFFF7A00L to "Orange"
                    )
                    highlightColors.forEach { (colorArgb, name) ->
                        val isSelected = captionUiState.urduKaraokeHighlightColorArgb == colorArgb
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(colorArgb.toInt()))
                                .border(
                                    if (isSelected) 2.dp else 1.dp,
                                    if (isSelected) Color.White else Color.Black.copy(alpha = 0.4f),
                                    CircleShape
                                )
                                .clickable { onUrduHighlightColorChange(colorArgb) }
                                .testTag("caption-urdu-highlight-$name")
                        )
                    }
                }
            }
        } else {
            Text(
                if (captionUiState.language != "en") "Select Urdu, Sindhi or Hindi to enable Urdu Karaoke with Nastaliq font."
                else "Word mode shows one word at a time. Full-phrase karaoke highlights each measured word. Some speech may not support word timing; captions stay unchanged if timing fails.",
                color = ApexThemeTokens.current.textSecondary, fontSize = 10.sp
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ApexThemeTokens.current.bgElevated)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Filler words", color = ApexThemeTokens.current.textPrimary, fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                TextButton(onClick = { onFillerWordsChange(CaptionFillerDetector.defaultWords) }) {
                    Text("Reset", fontSize = 10.sp)
                }
            }
            Text("Saved for the app. Repeated words (for example, ‘the the’) are checked separately.",
                color = ApexThemeTokens.current.textTertiary, fontSize = 10.sp)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(fillerWords, key = { it }) { word ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(ApexThemeTokens.current.bgSurface)
                            .border(1.dp, ApexThemeTokens.current.border, RoundedCornerShape(16.dp))
                            .padding(start = 9.dp, end = 5.dp, top = 3.dp, bottom = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(word, color = ApexThemeTokens.current.textSecondary, fontSize = 10.sp)
                        Icon(Icons.Default.Close, contentDescription = "Remove $word",
                            tint = ApexThemeTokens.current.textTertiary,
                            modifier = Modifier.size(19.dp).clickable {
                                onFillerWordsChange(fillerWords - word)
                            }.padding(4.dp))
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = newFillerWord,
                    onValueChange = { newFillerWord = it },
                    label = { Text("Add one word") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ApexThemeTokens.current.primary,
                        unfocusedBorderColor = ApexThemeTokens.current.border,
                        focusedLabelColor = ApexThemeTokens.current.primary
                    )
                )
                Icon(Icons.Default.Add, contentDescription = "Add filler word",
                    tint = ApexThemeTokens.current.primary,
                    modifier = Modifier.size(28.dp).clickable {
                        val entry = CaptionFillerDetector.normalizeList(listOf(newFillerWord)).singleOrNull()
                        if (entry != null && entry !in fillerWords) {
                            onFillerWordsChange(fillerWords + entry)
                            newFillerWord = ""
                        }
                    }.padding(4.dp))
            }
            if (hasAutoCaptions) {
                OutlinedButton(
                    onClick = onReviewFillers,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Review & Remove Fillers", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (captionUiState.manualLyricsOpen) {
            var inputLyrics by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = onCloseManualLyrics,
                title = { Text("Paste Song Lyrics / Timing Fallback", fontSize = 14.sp, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Paste lyrics line-by-line (Urdu or Roman Urdu). Each line is given measured duration and word-by-word karaoke highlight with Nastaliq font.",
                            fontSize = 11.sp,
                            color = ApexThemeTokens.current.textSecondary
                        )
                        OutlinedTextField(
                            value = inputLyrics,
                            onValueChange = { inputLyrics = it },
                            placeholder = { Text("ہم دیکھیں گے\nلازم ہے کہ ہم بھی دیکھیں گے") },
                            modifier = Modifier.fillMaxWidth().height(140.dp).testTag("manual-lyrics-input"),
                            minLines = 4,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ApexThemeTokens.current.primary,
                                unfocusedBorderColor = ApexThemeTokens.current.border
                            )
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (inputLyrics.isNotBlank()) {
                                onApplyManualLyrics(inputLyrics)
                            }
                            onCloseManualLyrics()
                        },
                        modifier = Modifier.testTag("manual-lyrics-apply-button")
                    ) {
                        Text("Apply Lyrics")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onCloseManualLyrics) {
                        Text("Cancel")
                    }
                }
            )
        }

        if (fillerReviewState.isOpen) {
            CaptionFillerReviewDialog(
                state = fillerReviewState,
                onSelected = onFillerSelected,
                onApply = onApplyFillerRemoval,
                onDismiss = onCloseFillerReview
            )
        }

        if (phase == CaptionPhase.NEED_DOWNLOAD) {
            // Model pack prompt — routed through PackManager (PR-C pattern).
            WhisperPackDownloadCard(
                onDownloaded = onAutoCaptions
            )
        }

        if (busy) {
            // Progress state — cancellable, never a dead button.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ApexThemeTokens.current.bgElevated)
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    captionUiState.message.ifBlank { "Working…" },
                    color = ApexThemeTokens.current.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                LinearProgressIndicator(
                    progress = { captionUiState.progress01.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = ApexThemeTokens.current.primary,
                    trackColor = Color(0xFF26334D)
                )
                Text(
                    "${(captionUiState.progress01 * 100).toInt()}%",
                    color = ApexThemeTokens.current.textSecondary,
                    fontSize = 11.sp
                )
                OutlinedButton(
                    onClick = onCancelCaptions,
                    shape = RoundedCornerShape(10.dp),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp, ApexThemeTokens.current.textSecondary.copy(alpha = 0.5f)
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = ApexThemeTokens.current.textSecondary
                    ),
                    modifier = Modifier.fillMaxWidth().height(38.dp)
                ) {
                    Text("Cancel", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        } else if (phase != CaptionPhase.NEED_DOWNLOAD) {
            Button(
                onClick = onAutoCaptions,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ApexThemeTokens.current.primary,
                    contentColor = ApexThemeTokens.current.bgDeep
                ),
                modifier = Modifier.fillMaxWidth().height(46.dp)
            ) {
                Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Generate Auto Captions", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (phase == CaptionPhase.DONE && captionUiState.segmentsAdded > 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF0F2E1F))
                    .border(1.dp, Color(0xFF34D399), RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Text(
                    captionUiState.message + " — editable timed text overlays.",
                    color = Color(0xFF6EE7B7),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        if (phase == CaptionPhase.FAILED) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF2E1A1A))
                    .border(1.dp, Color(0xFFF87171), RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Text(
                    captionUiState.message.ifBlank { "Something went wrong." },
                    color = Color(0xFFFCA5A5),
                    fontSize = 12.sp
                )
            }
        }

        if (hasAutoCaptions && !busy) {
            OutlinedButton(
                onClick = onClearCaptions,
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp, Color(0xFFF87171).copy(alpha = 0.7f)
                ),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFF87171)),
                modifier = Modifier.fillMaxWidth().height(42.dp)
            ) {
                Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Clear Auto Captions", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        SubtitleFileSection(
            hasCaptions = hasAutoCaptions,
            onImportSubtitles = onImportSubtitles,
            onExportSubtitles = onExportSubtitles,
            onSubtitleError = onSubtitleError
        )

        if (hasAutoCaptions) {
            CaptionTranslateSection(
                state = captionTranslateUiState,
                onSourceChange = onCaptionTranslateSourceChange,
                onTargetChange = onCaptionTranslateTargetChange,
                onTranslate = onTranslateCaptions,
                onConfirmDownload = onConfirmCaptionDownload,
                onCancel = onCancelCaptionTranslation,
                onClearTranslated = onClearTranslatedCaptions,
                translatedCaptionLanguage = translatedCaptionLanguage
            )
        }
    }
}

@Composable
private fun CaptionLanguageChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (selected) ApexThemeTokens.current.primary.copy(alpha = 0.18f)
                else ApexThemeTokens.current.bgElevated
            )
            .border(
                1.dp,
                if (selected) ApexThemeTokens.current.primary else ApexThemeTokens.current.border,
                RoundedCornerShape(16.dp)
            )
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (selected) ApexThemeTokens.current.primary else ApexThemeTokens.current.textSecondary,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

/**
 * Caption translation (ML Kit Translate, on-device): source/target
 * pickers, the language-pack download confirmation, cancellable progress,
 * and the result. The pack downloads ONLY from the confirmation card's
 * Confirm button — never from selecting a language or tapping Translate.
 */
@Composable
private fun CaptionTranslateSection(
    state: CaptionTranslateUiState,
    onSourceChange: (String) -> Unit,
    onTargetChange: (String) -> Unit,
    onTranslate: () -> Unit,
    onConfirmDownload: () -> Unit,
    onCancel: () -> Unit,
    onClearTranslated: () -> Unit,
    translatedCaptionLanguage: String?
) {
    val tPhase = state.phase
    val tBusy = tPhase == CaptionTranslatePhase.DOWNLOADING ||
        tPhase == CaptionTranslatePhase.TRANSLATING
    val needsConfirm = tPhase == CaptionTranslatePhase.NEEDS_DOWNLOAD_CONFIRM

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ApexThemeTokens.current.bgElevated)
            .border(1.dp, ApexThemeTokens.current.border, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            "Translate captions",
            color = ApexThemeTokens.current.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            "Runs 100% on-device. Your original captions stay unchanged — " +
                "the translation is added as its own caption lane with the same timings.",
            color = ApexThemeTokens.current.textSecondary,
            fontSize = 11.sp
        )

        Text(
            "From",
            color = ApexThemeTokens.current.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                CaptionLanguageChip(
                    label = "Auto",
                    selected = state.sourceLanguage == CaptionTranslationPlanner.SOURCE_AUTO,
                    enabled = !tBusy && !needsConfirm,
                    onClick = { onSourceChange(CaptionTranslationPlanner.SOURCE_AUTO) }
                )
            }
            items(CaptionTranslationPlanner.supportedLanguages) { language ->
                CaptionLanguageChip(
                    label = language.name,
                    selected = state.sourceLanguage == language.code,
                    enabled = !tBusy && !needsConfirm,
                    onClick = { onSourceChange(language.code) }
                )
            }
        }
        if (state.sourceLanguage == CaptionTranslationPlanner.SOURCE_AUTO) {
            Text(
                "Auto assumes the captions are English — pick the real language above if not.",
                color = ApexThemeTokens.current.textTertiary,
                fontSize = 10.sp
            )
        }

        Text(
            "To",
            color = ApexThemeTokens.current.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(CaptionTranslationPlanner.supportedLanguages) { language ->
                CaptionLanguageChip(
                    label = language.name,
                    selected = state.targetLanguage == language.code,
                    enabled = !tBusy && !needsConfirm,
                    onClick = { onTargetChange(language.code) }
                )
            }
        }

        when {
            needsConfirm -> {
                // Download confirmation — the ONLY path to a pack download.
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        state.message,
                        color = ApexThemeTokens.current.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        "The pack downloads once and stays on your device (you can delete it later from system storage). Translation itself works offline afterwards.",
                        color = ApexThemeTokens.current.textSecondary,
                        fontSize = 11.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onConfirmDownload,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ApexThemeTokens.current.primary,
                                contentColor = ApexThemeTokens.current.bgDeep
                            ),
                            modifier = Modifier.weight(1f).height(40.dp)
                        ) {
                            Text("Download & Translate", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onCancel,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).height(40.dp)
                        ) {
                            Text("Not now", fontSize = 12.sp)
                        }
                    }
                }
            }
            tBusy -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        state.message.ifBlank { "Working…" },
                        color = ApexThemeTokens.current.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    if (tPhase == CaptionTranslatePhase.DOWNLOADING) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = ApexThemeTokens.current.primary,
                            trackColor = Color(0xFF26334D)
                        )
                    } else {
                        LinearProgressIndicator(
                            progress = { state.progress01.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = ApexThemeTokens.current.primary,
                            trackColor = Color(0xFF26334D)
                        )
                    }
                    OutlinedButton(
                        onClick = onCancel,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(38.dp)
                    ) {
                        Text("Cancel", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            else -> {
                Button(
                    onClick = onTranslate,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ApexThemeTokens.current.primary,
                        contentColor = ApexThemeTokens.current.bgDeep
                    ),
                    modifier = Modifier.fillMaxWidth().height(44.dp)
                ) {
                    Text("Translate Captions", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (tPhase == CaptionTranslatePhase.DONE && state.message.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF0F2E1F))
                    .border(1.dp, Color(0xFF34D399), RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Text(
                    state.message,
                    color = Color(0xFF6EE7B7),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        if (tPhase == CaptionTranslatePhase.FAILED && state.message.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF2E1A1A))
                    .border(1.dp, Color(0xFFF87171), RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Text(
                    state.message,
                    color = Color(0xFFFCA5A5),
                    fontSize = 12.sp
                )
            }
        }

        if (translatedCaptionLanguage != null && !tBusy && !needsConfirm) {
            val name = CaptionTranslationPlanner.nameFor(translatedCaptionLanguage)
                ?: translatedCaptionLanguage
            OutlinedButton(
                onClick = onClearTranslated,
                shape = RoundedCornerShape(10.dp),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp, Color(0xFFF87171).copy(alpha = 0.7f)
                ),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFF87171)),
                modifier = Modifier.fillMaxWidth().height(40.dp)
            ) {
                Text("Remove $name translation", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun CaptionFillerReviewDialog(
    state: CaptionFillerReviewState,
    onSelected: (String, Boolean) -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Review filler words") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Choose which measured word ranges to remove from captions and the main timeline. Nothing changes until you apply.",
                    fontSize = 12.sp)
                state.message?.let { Text(it, color = ApexThemeTokens.current.textSecondary, fontSize = 11.sp) }
                if (state.findings.isNotEmpty()) {
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                        items(state.findings, key = { it.id }) { finding ->
                            val word = finding.timedWord
                            val checked = finding.id in state.selectedIds
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    onSelected(finding.id, !checked)
                                }.padding(vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = checked, onCheckedChange = { onSelected(finding.id, it) })
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Remove ‘${word.word}’ · ${formatFillerTime(word.startMs)}–${formatFillerTime(word.endMs)}",
                                        color = ApexThemeTokens.current.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    Text(
                                        when (finding.kind) {
                                            com.apexstudio.app.data.captions.FillerMatchKind.WORD_LIST -> "Filler list match"
                                            com.apexstudio.app.data.captions.FillerMatchKind.REPEATED_WORD -> "Repeated word"
                                            com.apexstudio.app.data.captions.FillerMatchKind.WORD_LIST_AND_REPEATED -> "Filler list + repeated word"
                                        },
                                        color = ApexThemeTokens.current.textTertiary, fontSize = 10.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = if (state.findings.isEmpty()) onDismiss else onApply,
                enabled = state.findings.isEmpty() || state.selectedIds.isNotEmpty()) {
                Text(if (state.findings.isEmpty()) "Close" else "Remove selected")
            }
        },
        dismissButton = {
            if (state.findings.isNotEmpty()) TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun formatFillerTime(timeMs: Long): String {
    val safe = timeMs.coerceAtLeast(0L)
    val totalSeconds = safe / 1_000L
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds / 60L) % 60L
    val seconds = totalSeconds % 60L
    val millis = safe % 1_000L
    return if (hours > 0L) String.format(Locale.ROOT, "%d:%02d:%02d.%03d", hours, minutes, seconds, millis)
    else String.format(Locale.ROOT, "%02d:%02d.%03d", minutes, seconds, millis)
}

/**
 * Whisper model download prompt. The model ships as 3 file packs
 * (encoder / decoder / tokens — one URL per pack is all PackManager
 * supports); this card downloads the missing ones, shows combined
 * progress, and fires [onDownloaded] when all 3 land so transcription
 * starts without another tap. No dead buttons: every pack state has a
 * working action.
 */
@Composable
private fun WhisperPackDownloadCard(
    onDownloaded: () -> Unit
) {
    val context = LocalContext.current
    val packs by PackManager.packsState.collectAsState()
    val items = WhisperCaptionEngine.PACK_IDS.mapNotNull { id ->
        packs.find { it.pack.id == id }
    }
    val allDownloaded = items.size == WhisperCaptionEngine.PACK_IDS.size &&
        items.all { it.state is PackManager.PackState.Downloaded }

    // Auto-proceed once the full model is on disk.
    LaunchedEffect(allDownloaded) {
        if (allDownloaded) onDownloaded()
    }

    val downloading = items.filter { it.state is PackManager.PackState.Downloading }
    val failed = items.filter { it.state is PackManager.PackState.Failed }
    val totalBytes = items.sumOf { it.pack.sizeBytes }.coerceAtLeast(1L)
    val doneBytes = items.sumOf { item ->
        when (val s = item.state) {
            is PackManager.PackState.Downloading -> s.doneBytes
            is PackManager.PackState.Downloaded -> item.pack.sizeBytes
            else -> 0L
        }
    }
    val fraction = (doneBytes.toFloat() / totalBytes).coerceIn(0f, 1f)

    fun downloadMissing() {
        WhisperCaptionEngine.PACK_IDS.forEach { id ->
            val st = packs.find { it.pack.id == id }?.state
            if (st !is PackManager.PackState.Downloaded &&
                st !is PackManager.PackState.Downloading
            ) {
                PackManager.download(context, id)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ApexThemeTokens.current.bgElevated)
            .border(1.dp, ApexThemeTokens.current.primary.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            "Caption support needed",
            color = ApexThemeTokens.current.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            "Download caption support once to create editable captions (~103 MB).",
            color = ApexThemeTokens.current.textSecondary,
            fontSize = 11.sp
        )
        when {
            downloading.isNotEmpty() -> {
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth().height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = ApexThemeTokens.current.primary,
                    trackColor = Color(0xFF26334D)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Downloading caption support ${(fraction * 100).toInt()}%…",
                        color = ApexThemeTokens.current.primary,
                        fontSize = 11.sp
                    )
                    androidx.compose.foundation.text.ClickableText(
                        text = androidx.compose.ui.text.AnnotatedString("Cancel"),
                        style = androidx.compose.ui.text.TextStyle(
                            color = ApexThemeTokens.current.textSecondary, fontSize = 11.sp
                        ),
                        onClick = {
                            WhisperCaptionEngine.PACK_IDS.forEach {
                                PackManager.cancel(context, it)
                            }
                        }
                    )
                }
            }
            failed.isNotEmpty() -> {
                Text(
                    "Download failed. Check your connection and try again.",
                    color = Color(0xFFFCA5A5),
                    fontSize = 11.sp
                )
                Button(
                    onClick = { downloadMissing() },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ApexThemeTokens.current.primary,
                        contentColor = ApexThemeTokens.current.bgDeep
                    ),
                    modifier = Modifier.fillMaxWidth().height(42.dp)
                ) {
                    Text("Retry Download", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            else -> {
                Button(
                    onClick = { downloadMissing() },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ApexThemeTokens.current.primary,
                        contentColor = ApexThemeTokens.current.bgDeep
                    ),
                    modifier = Modifier.fillMaxWidth().height(42.dp)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Download caption support (~103 MB)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * One bubble template tile: the real TextBubble geometry drawn
 * behind the sample words, so the tile shows the look that applies.
 */
@Composable
private fun BubbleSampleCard(
    template: com.apexstudio.app.data.text.TextBubble.BubbleTemplate,
    sampleText: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(74.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(Color(0xFF1C2433))
            .border(
                1.5.dp,
                if (isSelected) ApexThemeTokens.current.primary else ApexThemeTokens.current.border,
                RoundedCornerShape(9.dp)
            )
            .clickable(onClick = onClick)
            .testTag("text-bubble-${template.id}")
            .semantics {
                this.selected = isSelected
                contentDescription = "${template.label} bubble; tap to apply"
            }
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .drawBubbleTile(template),
            contentAlignment = Alignment.Center
        ) {
            Text(
                sampleText.take(18),
                color = Color(template.theme.textArgb.toInt()),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 14.dp)
            )
        }
        Text(
            template.label,
            color = ApexThemeTokens.current.textSecondary,
            fontSize = 8.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun Modifier.drawBubbleTile(
    template: com.apexstudio.app.data.text.TextBubble.BubbleTemplate
): Modifier = drawBehind {
    val padX = size.width * 0.10f
    val padY = size.height * 0.16f
    val primitives = com.apexstudio.app.data.text.TextBubble.primitives(
        shape = template.shape,
        tail = com.apexstudio.app.data.text.TextBubble.Tail.BOTTOM_LEFT,
        left = padX, top = padY,
        right = size.width - padX, bottom = size.height - padY,
        padX = padX * 0.7f, padY = padY * 0.7f
    )
    drawTextBubblePrimitives(
        primitives = primitives,
        fill = Color(template.theme.fillArgb.toInt()),
        outline = Color(template.theme.outlineArgb.toInt()),
        outlineWidthPx = 2f
    )
}

/**
 * Presets tab: starter looks + the user's saved looks. Saving
 * captures the selected item's full style+animation+bubble combo;
 * presets persist across projects in SavedTextPresetStore. User
 * presets can be renamed and deleted; starters are fixed.
 */
@Composable
private fun SavedPresetsTab(
    selected: TextOverlay?,
    onApplySavedPreset: (com.apexstudio.app.data.text.SavedTextPreset) -> Unit
) {
    val context = LocalContext.current.applicationContext
    val store = remember(context) {
        com.apexstudio.app.data.text.SavedTextPresetStore(context)
    }
    var presets by remember(store) { mutableStateOf(store.loadAll()) }
    var nameField by remember { mutableStateOf("") }
    var renamingId by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    Text(
        "Saved looks  ·  tap to apply",
        color = ApexThemeTokens.current.primary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold
    )
    Text(
        "Font, colour, effects, animation and bubble in one tap. Your words stay.",
        color = ApexThemeTokens.current.textSecondary,
        fontSize = 10.sp
    )
    Spacer(Modifier.height(6.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        OutlinedTextField(
            value = nameField,
            onValueChange = { nameField = it },
            singleLine = true,
            placeholder = {
                Text(
                    if (renamingId != null) "New name" else "Preset name",
                    color = ApexThemeTokens.current.textTertiary,
                    fontSize = 11.sp
                )
            },
            textStyle = androidx.compose.ui.text.TextStyle(
                color = ApexThemeTokens.current.textPrimary, fontSize = 12.sp
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ApexThemeTokens.current.primary,
                unfocusedBorderColor = ApexThemeTokens.current.border,
                focusedContainerColor = ApexThemeTokens.current.bgElevated,
                unfocusedContainerColor = ApexThemeTokens.current.bgElevated,
                cursorColor = ApexThemeTokens.current.primary
            ),
            modifier = Modifier.weight(1f).testTag("text-preset-name-field")
        )
        // Rename needs only a name; saving a new look also needs a selected item.
        val canSave = nameField.isNotBlank() && (renamingId != null || selected != null)
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (canSave) ApexThemeTokens.current.primary
                    else ApexThemeTokens.current.bgElevated
                )
                .clickable(enabled = canSave) {
                    val renaming = renamingId
                    if (renaming != null) {
                        val next = store.rename(renaming, nameField)
                        if (next != null) {
                            presets = next
                            message = "Renamed to “${nameField.trim()}”"
                            renamingId = null
                            nameField = ""
                        } else {
                            message = "That name is already used"
                        }
                    } else if (selected != null) {
                        val preset = com.apexstudio.app.data.text.SavedTextPreset.capture(
                            id = "user_${System.currentTimeMillis()}",
                            name = nameField,
                            overlay = selected
                        )
                        val next = store.save(preset)
                        if (next != null) {
                            presets = next
                            message = "Saved “${nameField.trim()}” — it stays across projects"
                            nameField = ""
                        } else {
                            message = "Give the preset a name first"
                        }
                    }
                }
                .testTag("text-preset-save")
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                if (renamingId != null) "Rename" else "Save look",
                color = if (canSave) ApexThemeTokens.current.bgDeep
                    else ApexThemeTokens.current.textTertiary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
    if (selected == null && renamingId == null) {
        Text(
            "Select or add a text item to save its look; starters below apply right away.",
            color = ApexThemeTokens.current.textTertiary, fontSize = 9.sp,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
    message?.let {
        Text(
            it,
            color = ApexThemeTokens.current.primary, fontSize = 10.sp,
            modifier = Modifier.padding(top = 4.dp).testTag("text-preset-message")
        )
    }
    Spacer(Modifier.height(8.dp))
    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
        columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(3),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        modifier = Modifier.fillMaxWidth().height(216.dp).testTag("text-saved-preset-grid")
    ) {
        items(presets.size, key = { presets[it].id }) { index ->
            val preset = presets[index]
            val isSel = selected?.presetId == preset.id
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(
                        preset.bubbleColorArgb?.let { Color(it.toInt()) }
                            ?: preset.bgArgb?.let { Color(it.toInt()) }
                            ?: Color(0xFF1C2433)
                    )
                    .border(
                        1.5.dp,
                        if (isSel) ApexThemeTokens.current.primary else ApexThemeTokens.current.border,
                        RoundedCornerShape(9.dp)
                    )
                    .clickable { onApplySavedPreset(preset) }
                    .testTag("text-saved-preset-${preset.id}")
                    .semantics {
                        this.selected = isSel
                        contentDescription = "${preset.name} preset; tap to apply"
                    }
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "Aa",
                    color = Color(preset.colorArgb.toInt()),
                    fontSize = 18.sp,
                    fontWeight = if (preset.isBold) FontWeight.Bold else FontWeight.Normal,
                    fontStyle = if (preset.isItalic) {
                        androidx.compose.ui.text.font.FontStyle.Italic
                    } else {
                        androidx.compose.ui.text.font.FontStyle.Normal
                    },
                    fontFamily = rememberTextFontFamily(preset.fontFamily, preset.isBold, preset.isItalic)
                )
                Text(
                    preset.name,
                    color = ApexThemeTokens.current.textSecondary,
                    fontSize = 8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!preset.isStarter) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Rename",
                            color = ApexThemeTokens.current.primary,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clickable {
                                    renamingId = preset.id
                                    nameField = preset.name
                                    message = null
                                }
                                .testTag("text-saved-preset-rename-${preset.id}")
                                .padding(vertical = 3.dp)
                        )
                        Text(
                            "Delete",
                            color = ApexPalette.Danger,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clickable {
                                    // If the store is corrupt/unreadable,
                                    // delete refuses to write and returns
                                    // null — keep the current list rather
                                    // than clobbering presets with empty.
                                    store.delete(preset.id)?.let { presets = it }
                                    if (renamingId == preset.id) {
                                        renamingId = null
                                        nameField = ""
                                    }
                                    message = "Deleted “${preset.name}”"
                                }
                                .testTag("text-saved-preset-delete-${preset.id}")
                                .padding(vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}
