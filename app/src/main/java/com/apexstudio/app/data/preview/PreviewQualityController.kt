package com.apexstudio.app.data.preview

import android.content.Context
import android.os.PowerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Android glue for the preview-quality policy (gap report §3).
 *
 * Owns the two runtime signals the pure policy cannot see:
 *
 * - Thermal status: polled from [PowerManager.getCurrentThermalStatus]
 *   (API 29+; below that, throttling is permanently false — minSdk is
 *   26) by the editor every few seconds while it is open. SEVERE or
 *   worse forces the 360p tier. Polling is used instead of
 *   `OnThermalStatusChangedListener`: a binder read every 5s is
 *   negligible, and there is no listener to leak.
 * - Dropped frames: forwarded from the main player's Media3
 *   `AnalyticsListener.onDroppedVideoFrames` into
 *   [PreviewAdaptiveDowngrader].
 *
 * Every state change bumps [revision]; the editor collects it and
 * re-resolves + re-applies the cap.
 */
class PreviewQualityController {

    private val downgrader = PreviewAdaptiveDowngrader()

    @Volatile
    var isThermalThrottling: Boolean = false
        private set

    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    @Volatile
    private var lastResolvedTier: PreviewTier = PreviewTier.TIER_720

    @Volatile
    private var powerManager: PowerManager? = null

    fun start(context: Context) {
        if (powerManager == null) {
            powerManager = context.applicationContext.getSystemService(PowerManager::class.java)
        }
        pollThermal()
    }

    /** Drop the system-service reference (editor disposed). */
    fun release() {
        powerManager = null
    }

    /** Re-read the thermal status; bumps [revision] when it flips. */
    fun pollThermal() {
        val pm = powerManager ?: return
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) return
        // SEVERE is the first status Android documents as impacting
        // the user experience (MODERATE already throttles but is
        // transient on most devices); CRITICAL / EMERGENCY / SHUTDOWN
        // are above it and also force 360p.
        val throttling = pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE
        if (throttling != isThermalThrottling) {
            isThermalThrottling = throttling
            if (!throttling) downgrader.reset()
            bump()
        }
    }

    /** Feed a dropped-frame delta from the main player's analytics listener. */
    fun onDroppedVideoFrames(count: Int) {
        if (downgrader.onDroppedFrames(count, lastResolvedTier.ordinal)) bump()
    }

    /** Base inputs changed (clip layout / effects): clear the latch. */
    fun onBaseInputsChanged() {
        downgrader.reset()
        bump()
    }

    fun resolve(inputs: PreviewPolicyInputs): PreviewVideoSize {
        val effective = inputs.copy(isThermalThrottling = inputs.isThermalThrottling || isThermalThrottling)
        val size = PreviewResolutionPolicy.resolve(effective, downgrader.downgradeSteps)
        lastResolvedTier = size.tier
        return size
    }

    private fun bump() {
        _revision.value += 1
    }
}
