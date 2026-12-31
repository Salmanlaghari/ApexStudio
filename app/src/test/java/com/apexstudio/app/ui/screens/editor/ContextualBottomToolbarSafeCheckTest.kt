package com.apexstudio.app.ui.screens.editor

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ContextualBottomToolbarSafeCheckTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun testContextualBottomToolbarRendersWithoutCheckCrash() {
        rule.setContent {
            ContextualBottomToolbar(
                selectionKind = ToolbarSelectionKind.VIDEO,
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
                onNext = {}
            )
        }
        // Verify primary toolbar item is displayed safely without IllegalStateException
        rule.onNodeWithText("Split").assertExists()
    }
}
