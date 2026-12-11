package com.apexstudio.app.ui.screens.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VideoSettingsPrefsTest {

    @Test
    fun defaultsMatchSettingsCopy() {
        assertEquals(
            VideoSettingsPrefs(
                defaultExportResolution = "1080P",
                defaultExportFps = 60,
                previewQuality = "Auto",
                ultraHdrDefault = false,
                showFrameStepButtons = true,
                autosaveEnabled = true,
                autosaveIntervalSec = 30
            ),
            VideoSettingsPrefs()
        )
    }

    @Test
    fun normalizationClampsUnknownValuesToDefaults() {
        assertEquals(
            VideoSettingsPrefs(),
            SettingsPreferences.normalizeVideoSettings(
                VideoSettingsPrefs(
                    defaultExportResolution = "8K",
                    defaultExportFps = 120,
                    previewQuality = "Ultra",
                    autosaveIntervalSec = 5
                )
            )
        )
        val valid = VideoSettingsPrefs(
            defaultExportResolution = "4K",
            defaultExportFps = 24,
            previewQuality = "Balanced",
            ultraHdrDefault = true,
            showFrameStepButtons = false,
            autosaveEnabled = false,
            autosaveIntervalSec = 15
        )
        assertEquals(valid, SettingsPreferences.normalizeVideoSettings(valid))
    }

    @Test
    fun videoSettingsPersistThroughDataStore() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        try {
            SettingsPreferences.setDefaultExportResolution(context, "1440P")
            SettingsPreferences.setDefaultExportFps(context, 30)
            SettingsPreferences.setPreviewQuality(context, "High")
            SettingsPreferences.setUltraHdrDefault(context, true)
            SettingsPreferences.setShowFrameStepButtons(context, false)
            SettingsPreferences.setAutosaveEnabled(context, false)
            SettingsPreferences.setAutosaveIntervalSec(context, 60)

            assertEquals(
                VideoSettingsPrefs(
                    defaultExportResolution = "1440P",
                    defaultExportFps = 30,
                    previewQuality = "High",
                    ultraHdrDefault = true,
                    showFrameStepButtons = false,
                    autosaveEnabled = false,
                    autosaveIntervalSec = 60
                ),
                SettingsPreferences.videoSettings(context).first()
            )
        } finally {
            // Leave predictable defaults for other tests sharing the
            // Robolectric process and the same DataStore file.
            val defaults = VideoSettingsPrefs()
            SettingsPreferences.setDefaultExportResolution(context, defaults.defaultExportResolution)
            SettingsPreferences.setDefaultExportFps(context, defaults.defaultExportFps)
            SettingsPreferences.setPreviewQuality(context, defaults.previewQuality)
            SettingsPreferences.setUltraHdrDefault(context, defaults.ultraHdrDefault)
            SettingsPreferences.setShowFrameStepButtons(context, defaults.showFrameStepButtons)
            SettingsPreferences.setAutosaveEnabled(context, defaults.autosaveEnabled)
            SettingsPreferences.setAutosaveIntervalSec(context, defaults.autosaveIntervalSec)
        }
    }
}
