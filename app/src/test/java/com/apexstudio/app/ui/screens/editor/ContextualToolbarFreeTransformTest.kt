package com.apexstudio.app.ui.screens.editor

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The contextual clip bar must expose the unified free transform (pinch zoom,
 * two-finger rotate, X/Y) for an overlay (PiP) selection, and must not expose
 * a dead button for a main-track clip (the panel writes to the keyframe track).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ContextualToolbarFreeTransformTest {

    @get:Rule
    val rule = createComposeRule()

    private fun render(overlaySelected: Boolean) {
        rule.setContent {
            ContextualBottomToolbar(
                selectionKind = ToolbarSelectionKind.VIDEO,
                isOverlaySelected = overlaySelected,
                onSplit = {},
                onTrim = {},
                onSpeed = {},
                onVolume = {},
                onReplace = {},
                onAnimation = {},
                onDelete = {},
                onBackground = {},
                onFade = {},
                onBeats = {},
                onPhotoCrop = {},
                onPhotoAdjust = {},
                onPhotoFilters = {},
                onPhotoRotate = {},
                onFilters = {},
                onLenses = {},
                onLaghariPack = {},
                onEffects = {},
                onText = {},
                onDraw = {},
                onMagic = {},
                onStickers = {},
                onTransition = {},
                onAddOverlayImage = {},
                onAddOverlayVideo = {},
                onAi = {},
                onMusic = {},
                onFaceTrack = {},
                onChromaKey = {},
                onMask = {},
                onHslArea = {},
                onAdjust = {},
                onProjectVideoTools = {},
                onStockLibrary = {},
                onUpscaleSheet = {},
                onWatermark = {},
                onBeatSync = {},
                onObjectTracking = {},
                onAdvancedSettings = {},
                onHistory = {},
                onCollapse = {},
                onDuplicate = {},
                onOverlayProps = {},
                onSignature = {},
                onAudioMix = {},
                onRoyaltyMusic = {},
                onEditText = {},
                onToggleTextKeyframe = {},
                onDeleteText = {},
                onDeleteSticker = {},
                onToggleLayerVisibility = {},
                onToggleLayerLock = {},
                onToggleTrackMute = {},
                onToggleTransformBox = {},
                onTtsVoiceover = {},
                onRecord = {},
                onSfxLibrary = {},
                onDeviceAudio = {},
                onVoiceIsolate = {},
                onCaptions = {},
                onBanners = {},
                onChallenge = {},
                onArFace = {},
                onScopes = {},
                onBgRemover = {},
                onNovaLayers = {},
                onAeScripts = {},
                onNovaTools = {},
                onCrop = {},
                onPinSway = {},
                onLayoutPicker = {},
                onEditPack = {},
                onAutoClip = {},
                onNext = {},
                onFreeTransform = {}
            )
        }
    }

    @Test
    fun overlaySelectionShowsFreeTransformButton() {
        render(overlaySelected = true)
        rule.onNodeWithText("Free Transform").assertExists().performClick()
        rule.waitForIdle()
        assertFalse(rule.onAllNodesWithText("Free Transform").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun mainTrackSelectionDoesNotShowFreeTransformButton() {
        render(overlaySelected = false)
        assertFalse(rule.onAllNodesWithText("Free Transform").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun freeTransformButtonClickIsNotCrashedAndNoUiAssertion() {
        // Pure smoke: the button exists and is clickable for overlays; the
        // panel itself is driven from EditorScreen over vm.openFreeTransformPanel().
        render(overlaySelected = true)
        rule.onNodeWithText("Free Transform").performClick()
        rule.onNodeWithText("Free Transform").assertIsDisplayed()
    }
}
