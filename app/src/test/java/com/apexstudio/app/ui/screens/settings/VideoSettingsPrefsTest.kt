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
                showFrameStepButtons = false,
                autosaveEnabled = true,
                autosaveIntervalSec = 30,
                slideshowPhotoSec = 2,
                slideshowZoom = true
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
                    autosaveIntervalSec = 5,
                    slideshowPhotoSec = 4
                )
            )
        )
        assertEquals(
            2,
            SettingsPreferences.normalizeVideoSettings(
                VideoSettingsPrefs(slideshowPhotoSec = 0)
            ).slideshowPhotoSec
        )
        assertEquals(
            2,
            SettingsPreferences.normalizeVideoSettings(
                VideoSettingsPrefs(slideshowPhotoSec = 7)
            ).slideshowPhotoSec
        )
        val valid = VideoSettingsPrefs(
            defaultExportResolution = "4K",
            defaultExportFps = 24,
            previewQuality = "Balanced",
            ultraHdrDefault = true,
            showFrameStepButtons = false,
            autosaveEnabled = false,
            autosaveIntervalSec = 15,
            slideshowPhotoSec = 3,
            slideshowZoom = false
        )
        assertEquals(valid, SettingsPreferences.normalizeVideoSettings(valid))
        listOf(1, 2, 3, 5).forEach { sec ->
            assertEquals(
                sec,
                SettingsPreferences.normalizeVideoSettings(
                    VideoSettingsPrefs(slideshowPhotoSec = sec)
                ).slideshowPhotoSec
            )
        }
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
            SettingsPreferences.setSlideshowPhotoSec(context, 5)
            SettingsPreferences.setSlideshowZoom(context, false)

            assertEquals(
                VideoSettingsPrefs(
                    defaultExportResolution = "1440P",
                    defaultExportFps = 30,
                    previewQuality = "High",
                    ultraHdrDefault = true,
                    showFrameStepButtons = false,
                    autosaveEnabled = false,
                    autosaveIntervalSec = 60,
                    slideshowPhotoSec = 5,
                    slideshowZoom = false
                ),
                SettingsPreferences.videoSettings(context).first()
            )

            // Invalid values normalize to the closest allowed default on write.
            SettingsPreferences.setSlideshowPhotoSec(context, 4)
            assertEquals(
                2,
                SettingsPreferences.videoSettings(context).first().slideshowPhotoSec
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
            SettingsPreferences.setSlideshowPhotoSec(context, defaults.slideshowPhotoSec)
            SettingsPreferences.setSlideshowZoom(context, defaults.slideshowZoom)
        }
    }
}
