package com.apexstudio.app.domain.quality

import com.apexstudio.app.data.filter.FilterPreset
import com.apexstudio.app.domain.model.AdjustmentLayerClip
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.VideoAdjustments
import com.apexstudio.app.presentation.viewmodel.EditorPanelKey
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.applyQualityEnhanceMode
import com.apexstudio.app.presentation.viewmodel.applyQualityExportSelection
import com.apexstudio.app.presentation.viewmodel.closeQualityEnhancePanel
import com.apexstudio.app.presentation.viewmodel.keepOnlyEditorPanel
import com.apexstudio.app.presentation.viewmodel.openEditorPanelKeys
import com.apexstudio.app.presentation.viewmodel.openQualityEnhancePanel
import com.apexstudio.app.presentation.viewmodel.resetQualityAdjustField
import com.apexstudio.app.presentation.viewmodel.setQualitySplitCompare
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QualityEnhanceTest {

    @Test
    fun filterCategoryMapsRealPresetsWithoutInventingNames() {
        val custom = FilterPreset("my_lut", "My LUT", "General", "downloaded-lut://my_lut")
        val cinematic = FilterPreset("film_01", "Film 01", "Cinematic", "luts/film_01.cube")
        val morandi = FilterPreset("soft_clay", "Soft Clay", "Cool", "luts/soft_clay.cube")
        val featured = FilterPreset("creator_pop", "Creator Pop", "Creator Essentials", "luts/creator_pop.cube")

        assertEquals(
            QualityFilterCategory.CUSTOM,
            resolveQualityFilterCategory(custom, setOf("my_lut"))
        )
        assertEquals(
            QualityFilterCategory.CINEMATIC,
            resolveQualityFilterCategory(cinematic, emptySet())
        )
        assertEquals(
            QualityFilterCategory.MORANDI,
            resolveQualityFilterCategory(morandi, emptySet())
        )
        assertEquals(
            QualityFilterCategory.FEATURED,
            resolveQualityFilterCategory(featured, emptySet())
        )
    }

    @Test
    fun exposureMinus14MapsToShaderUniformAndMarksEditedDot() {
        val initial = VideoAdjustments()
        assertFalse(QualityAdjustField.EXPOSURE.isEdited(initial))
        assertEquals(0, QualityAdjustField.EXPOSURE.displayValue(initial))

        val edited = QualityAdjustField.EXPOSURE.applyDisplayValue(initial, -14)
        assertEquals(-0.14f, edited.exposure, 0.0001f)
        assertEquals(-14, QualityAdjustField.EXPOSURE.displayValue(edited))
        assertTrue(QualityAdjustField.EXPOSURE.isEdited(edited))

        val reset = QualityAdjustField.EXPOSURE.resetField(edited)
        assertEquals(0f, reset.exposure, 0.0001f)
        assertFalse(QualityAdjustField.EXPOSURE.isEdited(reset))
    }

    @Test
    fun saturationAndContrastConvertAroundNeutralOne() {
        val base = VideoAdjustments()
        val sat = QualityAdjustField.SATURATION.applyDisplayValue(base, 25)
        assertEquals(1.25f, sat.saturation, 0.0001f)
        assertEquals(25, QualityAdjustField.SATURATION.displayValue(sat))
        assertTrue(QualityAdjustField.SATURATION.isEdited(sat))

        val con = QualityAdjustField.CONTRAST.applyDisplayValue(base, -20)
        assertEquals(0.80f, con.contrast, 0.0001f)
        assertEquals(-20, QualityAdjustField.CONTRAST.displayValue(con))
        assertTrue(QualityAdjustField.CONTRAST.isEdited(con))
    }

    @Test
    fun exportSelectionLeavesDefaultsUnforcedUntilUserChooses() {
        val empty = QualityExportSelection()
        assertNull(empty.resolution)
        assertNull(empty.fps)
        assertTrue(empty.isValid)

        val valid = QualityExportSelection(resolution = "4K", fps = 60)
        assertTrue(valid.isValid)
        val invalid = QualityExportSelection(resolution = "99K", fps = 17)
        assertFalse(invalid.isValid)
    }

    @Test
    fun openAndCloseQualitySheetArbitratesPanelAndClearsSplitCompare() {
        val vm = EditorViewModel()
        vm._state.value = vm.state.value.copy(
            project = Project(id = "p1", name = "Test", durationMs = 5_000L)
        )
        vm.openQualityEnhancePanel()
        assertTrue(vm.state.value.qualityEnhancePanelOpen)
        assertTrue(EditorPanelKey.QUALITY_ENHANCE in vm.state.value.openEditorPanelKeys())

        vm.setQualitySplitCompare(true, 0.4f)
        assertEquals(1, vm.state.value.adjustments.splitMode)
        assertEquals(1, vm.state.value.project?.videoAdjustments?.splitMode)
        assertEquals(0.4f, vm.state.value.adjustments.splitPosition, 0.001f)

        vm.keepOnlyEditorPanel(EditorPanelKey.SPEED)
        assertFalse(vm.state.value.qualityEnhancePanelOpen)
        assertEquals(0, vm.state.value.adjustments.splitMode)
        assertEquals(0, vm.state.value.project?.videoAdjustments?.splitMode)

        vm.openQualityEnhancePanel()
        vm.setQualitySplitCompare(true, 0.65f)
        vm.closeQualityEnhancePanel()
        assertFalse(vm.state.value.qualityEnhancePanelOpen)
        assertEquals(0, vm.state.value.adjustments.splitMode)
        assertEquals(0, vm.state.value.project?.videoAdjustments?.splitMode)
    }

    @Test
    fun ultraHdReportsHonestMessageWhenNoProjectIsOpen() {
        val vm = EditorViewModel()
        assertEquals("Open a project first.", vm.applyQualityEnhanceMode(QualityEnhanceMode.ULTRA_HD))
    }

    @Test
    fun ultraHdAndPortraitRejectMissingOrNonVideoMainTrackSelection() {
        val vm = EditorViewModel()
        val photo = MediaClip(
            id = "img1",
            name = "Photo 1",
            uri = "content://photo/1",
            type = ClipType.IMAGE,
            durationMs = 3_000L,
            trimStartMs = 0L,
            trimEndMs = 3_000L,
            trackIndex = 0
        )
        vm._state.value = vm.state.value.copy(
            project = Project(id = "p2", name = "Photo", durationMs = 3_000L, clips = listOf(photo)),
            selectedClipId = photo.id
        )
        assertEquals(
            "Select a video clip on the main track first.",
            vm.applyQualityEnhanceMode(QualityEnhanceMode.ULTRA_HD)
        )
        // Must not silently replace the user's clip selection.
        assertEquals("img1", vm.state.value.selectedClipId)
        assertEquals(
            "Select a video clip on the main track first for Portrait enhance.",
            vm.applyQualityEnhanceMode(QualityEnhanceMode.PORTRAIT)
        )
    }

    @Test
    fun exportSelectionUpdatesExportStateOnlyForChosenFields() {
        val vm = EditorViewModel()
        vm.applyQualityExportSelection(QualityExportSelection(resolution = "4K", fps = null))
        assertEquals("4K", vm.export.value.settings.resolution)
        vm.applyQualityExportSelection(QualityExportSelection(resolution = null, fps = 30))
        assertEquals("4K", vm.export.value.settings.resolution)
        assertEquals(30, vm.export.value.settings.frameRate)
    }

    @Test
    fun resetQualityAdjustFieldReturnsFieldToDefault() {
        val vm = EditorViewModel()
        vm.resetQualityAdjustField(QualityAdjustField.EXPOSURE)
        assertEquals(0f, vm.state.value.adjustments.exposure, 0.0001f)
    }

    @Test
    fun splitCompareAndClosePreserveProjectGradeWhenAdjustmentLayerTargeted() {
        val projectGrade = VideoAdjustments(exposure = 0.25f)
        val layerGrade = VideoAdjustments(exposure = -0.14f)
        val layer = AdjustmentLayerClip(id = "layer1", adjustments = layerGrade)
        val vm = EditorViewModel()
        vm._state.value = vm.state.value.copy(
            project = Project(
                id = "p3",
                name = "Layered",
                durationMs = 5_000L,
                videoAdjustments = projectGrade,
                adjustmentLayers = listOf(layer)
            ),
            gradeTargetLayerId = layer.id,
            adjustments = layerGrade
        )

        vm.openQualityEnhancePanel()
        vm.setQualitySplitCompare(true, 0.35f)
        assertEquals(0.25f, vm.state.value.project!!.videoAdjustments.exposure, 0.0001f)
        assertEquals(0, vm.state.value.project!!.videoAdjustments.splitMode)
        assertEquals(1, vm.state.value.project!!.adjustmentLayers.first().adjustments.splitMode)
        assertEquals(0.35f, vm.state.value.project!!.adjustmentLayers.first().adjustments.splitPosition, 0.001f)

        vm.closeQualityEnhancePanel()
        assertEquals(0.25f, vm.state.value.project!!.videoAdjustments.exposure, 0.0001f)
        assertEquals(0, vm.state.value.project!!.videoAdjustments.splitMode)
        assertEquals(0, vm.state.value.project!!.adjustmentLayers.first().adjustments.splitMode)

        vm.openQualityEnhancePanel()
        vm.setQualitySplitCompare(true, 0.7f)
        vm.keepOnlyEditorPanel(EditorPanelKey.SPEED)
        assertEquals(0.25f, vm.state.value.project!!.videoAdjustments.exposure, 0.0001f)
        assertEquals(0, vm.state.value.project!!.videoAdjustments.splitMode)
        assertEquals(0, vm.state.value.project!!.adjustmentLayers.first().adjustments.splitMode)
    }
}
