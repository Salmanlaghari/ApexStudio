package com.apexstudio.app.ui.screens.editor.premium

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Pure JVM tests for the premium-chrome → real-editor routing. */
class PremiumChromeRoutingTest {

    @Test fun `every dock tool maps to a real editor action`() {
        val expected = listOf(
            PremiumDockAction.MEDIA, PremiumDockAction.AUDIO, PremiumDockAction.TEXT,
            PremiumDockAction.OVERLAY, PremiumDockAction.STICKERS, PremiumDockAction.FX,
            PremiumDockAction.AUTO_TEMPLATE, PremiumDockAction.FILTERS, PremiumDockAction.MORE
        )
        assertEquals(expected, PremiumDockTool.entries.map(::premiumDockAction))
        // Auto Template sits right after FX, like the classic toolbar.
        val autoIndex = PremiumDockTool.entries.indexOf(PremiumDockTool.AUTO_TEMPLATE)
        assertEquals(PremiumDockTool.FX, PremiumDockTool.entries[autoIndex - 1])
        assertEquals("Auto Template", PremiumDockTool.AUTO_TEMPLATE.label)
    }

    @Test fun `every view mode maps to a real view intent`() {
        assertEquals(PremiumViewIntent.FIT, premiumViewIntent(PremiumViewMode.FIT))
        assertEquals(PremiumViewIntent.COVER, premiumViewIntent(PremiumViewMode.COVER))
        assertEquals(PremiumViewIntent.COMPARE, premiumViewIntent(PremiumViewMode.COMPARE))
        assertEquals(PremiumViewIntent.FULLSCREEN, premiumViewIntent(PremiumViewMode.FULLSCREEN))
    }

    @Test fun `status only claims parity when the real compositor is ready`() {
        assertEquals(PremiumTransitionStatus.NONE, premiumTransitionStatus(0, true, true, false))
        assertEquals(PremiumTransitionStatus.PARITY, premiumTransitionStatus(2, true, true, false))
        assertEquals(PremiumTransitionStatus.PREVIEW_LIMITED, premiumTransitionStatus(2, true, false, false))
        assertEquals(PremiumTransitionStatus.PREVIEW_FALLBACK, premiumTransitionStatus(2, false, false, true))
        assertEquals(PremiumTransitionStatus.PREVIEW_FALLBACK, premiumTransitionStatus(2, false, false, false))
        assertNull(premiumTransitionStatusLabel(PremiumTransitionStatus.NONE))
        assertTrue(premiumTransitionStatusLabel(PremiumTransitionStatus.PARITY)!!.contains("No black frames"))
        assertTrue(premiumTransitionStatusLabel(PremiumTransitionStatus.PREVIEW_FALLBACK)!!.contains("still exports"))
    }

    @Test fun `settings preference is opt-in with a real DataStore key`() {
        val roots = listOf(
            File("app/src/main/java/com/apexstudio/app/ui/screens/settings/SettingsPreferences.kt"),
            File("src/main/java/com/apexstudio/app/ui/screens/settings/SettingsPreferences.kt"),
        )
        val file = roots.firstOrNull { it.isFile }
        assumeTrue("Source file needed for preference contract", file != null)
        val src = file!!.readText()
        assertTrue(src.contains("booleanPreferencesKey(\"editor_premium_chrome\")"))
        assertTrue(src.contains("fun premiumChrome(context: Context): Flow<Boolean>"))
        assertTrue(src.contains("preferences[premiumChromeKey] ?: false"))
        assertTrue(src.contains("suspend fun setPremiumChrome(context: Context, enabled: Boolean)"))
    }

    @Test fun `EditorScreenContent swaps chrome but never replaces the real preview`() {
        val roots = listOf(
            File("app/src/main/java/com/apexstudio/app/ui/screens/editor/EditorScreen.kt"),
            File("src/main/java/com/apexstudio/app/ui/screens/editor/EditorScreen.kt"),
        )
        val file = roots.firstOrNull { it.isFile }
        assumeTrue("Source file needed for integration contract", file != null)
        val src = file!!.readText()
        assertTrue(src.contains("SettingsPreferences.premiumChrome(context)"))
        assertTrue(src.contains("PremiumHeaderChrome(premiumChromeState, premiumChromeActions)"))
        assertTrue(src.contains("PremiumTransportChrome(premiumChromeState, premiumChromeActions)"))
        assertTrue(src.contains("PremiumDockChrome("))
        assertTrue("real preview must stay wired", src.contains("EditorPreviewSection("))
        assertTrue("transition watchdog must stay", src.contains("TransitionStallTracker") || src.contains("transitionPlaybackStalled("))
        assertTrue("real timeline transport stays in classic mode", src.contains("EditorTransportSection("))
        assertTrue("real toolbar stays in classic mode", src.contains("EditorBottomToolbarSection("))
        assertFalse("no design-only callbacks", src.contains("PremiumEditorScreen("))
    }
}
