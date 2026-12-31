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
            PremiumDockAction.MEDIA, PremiumDockAction.AUDIO, PremiumDockAction.AUDIO_MIX,
            PremiumDockAction.TEXT, PremiumDockAction.CAPTIONS, PremiumDockAction.OVERLAY,
            PremiumDockAction.STICKERS,
            PremiumDockAction.FX, PremiumDockAction.AUTO_TEMPLATE, PremiumDockAction.FILTERS,
            PremiumDockAction.MAGIC, PremiumDockAction.COLOUR, PremiumDockAction.ADJUST,
            PremiumDockAction.TRANSITION, PremiumDockAction.BACKGROUND,
            PremiumDockAction.MORE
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
        assertTrue(src.contains("PremiumTransportChrome(props.premiumChromeState, props.premiumChromeActions)"))
        assertTrue(src.contains("PremiumDockChrome("))
        assertTrue("real preview must stay wired", src.contains("EditorPreviewSection("))
        assertTrue("transition watchdog must stay", src.contains("TransitionStallTracker") || src.contains("transitionPlaybackStalled("))
        assertTrue("real timeline transport stays in classic mode", src.contains("EditorTransportSection("))
        // Premium replaces only the playback bar; the real timeline must
        // render in premium too (it was missing, pane empty, 20 Dec 2026).
        assertTrue(
            "premium must render the real timeline without the classic bar",
            src.contains("showPlaybackBar = !premiumChrome") ||
                src.contains("showPlaybackBar = !props.premiumChrome")
        )
        assertTrue("real toolbar stays in classic mode", src.contains("EditorBottomToolbarSection("))
        // Premium must not hide the contextual tools (Prince, 21 Dec
        // 2026): dock More opens the real More bar, a selection swaps
        // in the clip bar, Magic/Colour/Adjust/Audio Mix are dock tools.
        assertTrue(src.contains("PremiumDockAction.MORE -> premiumMoreOpen = true"))
        assertTrue(src.contains("PremiumDockAction.MAGIC -> vm.openMagicPanel()"))
        assertTrue(src.contains("PremiumDockAction.COLOUR -> onColor()"))
        assertTrue(src.contains("PremiumDockAction.ADJUST -> vm.openAdjustmentsPanel()"))
        assertTrue(src.contains("PremiumDockAction.AUDIO_MIX -> vm.openAudioMixer()"))
        assertTrue(src.contains("resolveToolbarSelection(state) == ToolbarSelectionKind.NONE"))
        assertFalse(
            "premium More must not open Advanced Settings",
            src.contains("PremiumDockAction.MORE -> vm.openAdvancedSettings()")
        )
        assertFalse("no design-only callbacks", src.contains("PremiumEditorScreen("))
    }

    @Test fun `premium header and dock fit a 360dp phone without cutting`() {
        fun source(rel: String): String? {
            val roots = listOf(File("app/src/main/java/$rel"), File("src/main/java/$rel"))
            return roots.firstOrNull { it.isFile }?.readText()
        }
        val header = source("com/apexstudio/app/ui/screens/editor/premium/PremiumEditorHeader.kt")
        assumeTrue("Source file needed for header contract", header != null)
        // Title column wider than the old 86dp that cut "ApexStudio",
        // export/title never wrap, view modes on their own full-width row.
        assertTrue(header!!.contains("Modifier.width(104.dp)"))
        assertTrue(header.contains("softWrap = false"))
        assertTrue(header.contains("PremiumViewModeBox("))
        assertTrue(header.contains("modifier = Modifier.fillMaxWidth()"))

        val body = source("com/apexstudio/app/ui/screens/editor/premium/PremiumEditorBody.kt")
        assumeTrue("Source file needed for dock contract", body != null)
        // 50dp items: Media..FX fully visible on 360dp, FX not half cut.
        assertTrue(body!!.contains("PremiumDockTool.AUTO_TEMPLATE) 68.dp else 50.dp"))
        assertTrue(body.contains("fontSize = 9.5.sp"))
    }
}
