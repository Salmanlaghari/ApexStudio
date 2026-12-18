package com.apexstudio.app.ui.screens.editor

import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.ComposeContentTestRule

/**
 * Deterministic manual-clock rendering for the editor panel tests that
 * otherwise die with AppNotIdleException at setContent (60s each; CI
 * evidence on PR #523). Kept only in the classes where CI proved it
 * (AdaptiveEditorWorkspaceTest, ColorGradingLutPanelFunctionalControlsTest,
 * TextDurationRangeCardTest); modal/lazy panel classes stay on the
 * auto-advancing clock with forkEvery=1 isolation (see build.gradle.kts).
 *
 * Freezing the clock alone is not enough: enter animations and layout
 * then never run and assertions see a half-rendered panel. So render
 * with a manual clock and advance it explicitly past every finite
 * animation (1s of frame time) before the test body runs. The clock
 * stays manual for the whole test; interactions that animate must
 * advance it again (clicks do so at their call sites, scrolling uses
 * [scrollToAndSettle]).
 */
internal fun ComposeContentTestRule.setContentSettled(content: @Composable () -> Unit) {
    mainClock.autoAdvance = false
    setContent(content)
    mainClock.advanceTimeBy(SETTLE_MS)
}

/**
 * Manual-clock replacement for performScrollTo: that API swipes and
 * waits for the scroll animation, which never progresses on a frozen
 * clock (one test hung for 49 minutes). Instead jump the scrollable
 * ancestor with its ScrollBy semantics action (instant, no animation)
 * until this node overlaps the root bounds, advancing the clock after
 * each jump so layout catches up.
 */
internal fun SemanticsNodeInteraction.scrollToAndSettle(
    rule: ComposeContentTestRule
): SemanticsNodeInteraction {
    repeat(MAX_SCROLL_STEPS) {
        val node = fetchSemanticsNode()
        var top = node
        while (top.parent != null) top = top.parent!!
        val root = top.boundsInRoot
        val bounds = node.boundsInRoot
        val visible = bounds.width > 0f && bounds.height > 0f &&
            bounds.left < root.right && bounds.right > root.left &&
            bounds.top < root.bottom && bounds.bottom > root.top
        if (visible) return this
        var ancestor = node.parent
        while (ancestor != null && SemanticsActions.ScrollBy !in ancestor.config) {
            ancestor = ancestor.parent
        }
        val scrollBy = ancestor?.config?.get(SemanticsActions.ScrollBy)?.action
            ?: return this
        val dx = when {
            bounds.left >= root.right -> SCROLL_STEP_PX
            bounds.right <= root.left -> -SCROLL_STEP_PX
            else -> 0f
        }
        val dy = when {
            bounds.top >= root.bottom -> SCROLL_STEP_PX
            bounds.bottom <= root.top -> -SCROLL_STEP_PX
            else -> 0f
        }
        if (dx == 0f && dy == 0f) return this
        scrollBy(dx, dy)
        rule.mainClock.advanceTimeBy(SETTLE_MS)
    }
    return this
}

private const val SETTLE_MS = 1_000L
private const val SCROLL_STEP_PX = 800f
private const val MAX_SCROLL_STEPS = 30
