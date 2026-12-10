package com.apexstudio.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * Timeline overhaul T2b (MV-6): the app's first haptic feedback.
 *
 * A deliberately thin wrapper over [LocalHapticFeedback] so drag
 * handlers depend on two semantic actions, not on Compose feedback
 * types:
 * - [tick]: light tick when a snap engages / changes target /
 *   disengages (callers gate this through [SnapHapticTracker], so it
 *   never fires per pointer event).
 * - [pickup]: stronger tick when a long-press drag picks a clip up
 *   (SEL-9/MV-1 — completes the pickup haptic T2a deferred).
 */
class TimelineHaptics(private val feedback: HapticFeedback) {

    fun tick() {
        feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun pickup() {
        feedback.performHapticFeedback(HapticFeedbackType.LongPress)
    }
}

@Composable
fun rememberTimelineHaptics(): TimelineHaptics {
    val feedback = LocalHapticFeedback.current
    return remember(feedback) { TimelineHaptics(feedback) }
}
