package com.apexstudio.app.ui.screens.settings

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LowEndSettingsTest {

    @Test
    fun lowEndModeDefaultsOffAndPersists() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        try {
            assertFalse(SettingsPreferences.lowEndPerformanceMode(context).first())
            SettingsPreferences.setLowEndPerformanceMode(context, true)
            assertTrue(SettingsPreferences.lowEndPerformanceMode(context).first())
            SettingsPreferences.setLowEndPerformanceMode(context, false)
            assertFalse(SettingsPreferences.lowEndPerformanceMode(context).first())
        } finally {
            SettingsPreferences.setLowEndPerformanceMode(context, false)
        }
    }

    @Test
    fun previewQualityChangesNeverChangeExportSettings() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        try {
            val before = SettingsPreferences.videoSettings(context).first()
            SettingsPreferences.setPreviewQuality(context, "720P")
            val after720 = SettingsPreferences.videoSettings(context).first()
            assertEquals("720P", after720.previewQuality)
            assertEquals(before.defaultExportResolution, after720.defaultExportResolution)
            assertEquals(before.defaultExportFps, after720.defaultExportFps)

            SettingsPreferences.setPreviewQuality(context, "540P")
            val after540 = SettingsPreferences.videoSettings(context).first()
            assertEquals("540P", after540.previewQuality)
            assertEquals(before.defaultExportResolution, after540.defaultExportResolution)
            assertEquals(before.defaultExportFps, after540.defaultExportFps)

            // Low-End mode is a separate preference and never rewrites export settings.
            SettingsPreferences.setLowEndPerformanceMode(context, true)
            val afterLowEnd = SettingsPreferences.videoSettings(context).first()
            assertEquals(before.defaultExportResolution, afterLowEnd.defaultExportResolution)
            assertEquals(before.defaultExportFps, afterLowEnd.defaultExportFps)
        } finally {
            val defaults = VideoSettingsPrefs()
            SettingsPreferences.setPreviewQuality(context, defaults.previewQuality)
            SettingsPreferences.setLowEndPerformanceMode(context, false)
        }
    }

    @Test
    fun unknownPreviewQualityNormalizesToAuto() {
        assertEquals(
            "Auto",
            SettingsPreferences.normalizeVideoSettings(
                VideoSettingsPrefs(previewQuality = "Ultra")
            ).previewQuality
        )
        assertEquals("720P", SettingsPreferences.normalizeVideoSettings(
            VideoSettingsPrefs(previewQuality = "720P")
        ).previewQuality)
        assertEquals("540P", SettingsPreferences.normalizeVideoSettings(
            VideoSettingsPrefs(previewQuality = "540P")
        ).previewQuality)
    }
}