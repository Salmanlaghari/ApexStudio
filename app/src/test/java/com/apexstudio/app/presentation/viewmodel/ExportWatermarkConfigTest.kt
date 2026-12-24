package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.ExportSettings
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.presentation.state.AudioStudioState
import com.apexstudio.app.presentation.state.EditorState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportWatermarkConfigTest {
    private val state = EditorState(project = Project("p", "Project", 1_000L))

    @Test fun `watermark is on by default in export settings and reaches project export config`() {
        assertTrue(ExportSettings().apexWatermarkEnabled)
        val config = buildProjectExportConfig(state, AudioStudioState(), ExportSettings())
        assertTrue(config.apexWatermarkEnabled)
    }

    @Test fun `watermark off for this export reaches project export config`() {
        val config = buildProjectExportConfig(
            state,
            AudioStudioState(),
            ExportSettings(apexWatermarkEnabled = false)
        )
        assertFalse(config.apexWatermarkEnabled)
    }
}
