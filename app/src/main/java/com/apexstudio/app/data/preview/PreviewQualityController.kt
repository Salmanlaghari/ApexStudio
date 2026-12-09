package com.apexstudio.app.data.preview

import android.content.Context
import android.os.Build
import android.os.PowerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executors

/**
 * Android glue for the preview-quality policy (gap report §3).
 *
 * Owns the two runtime signals the pure policy cannot see:
 *
 * - Thermal status: a [PowerManager.OnThermalStatusChangedListener]
 *   (API 29+; below that, throttling is permanently false — minSdk is
 *   26). THROTTLING or worse forces the 360p tier.
 * - Dropped frames: forwarded from the main player's Media3
 *   `AnalyticsListener.onDroppedVideoFrames` into
 *   [PreviewAdaptiveDowngrader].
 *
 * Every state change bumps [revision]; the editor collects it and
 * re-resolves + re-applies the cap. [start]/[stop] must be paired —
 * a leaked thermal listener on a system service is a battery bug.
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

    private var powerManager: PowerManager? = null
    private var thermalListener: PowerManager.OnThermalStatusChangedListener? = null
    private val listenerExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "preview-thermal-listener").apply { isDaemon = true }
    }

    fun start(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        if (thermalListener != null) return
        val pm = context.applicationContext.getSystemService(PowerManager::class.java) ?: return
        powerManager = pm
        isThermalThrottling = pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE
        val listener = PowerManager.OnThermalStatusChangedListener { status ->
            // SEVERE is the first status Android documents as
            // impacting the user experience (MODERATE already
            // throttles but is transient on most devices); CRITICAL /
            // EMERGENCY / SHUTDOWN are above it and also force 360p.
            val throttling = status >= PowerManager.THERMAL_STATUS_SEVERE
            if (throttling != isThermalThrottling) {
                isThermalThrottling = throttling
                if (!throttling) downgrader.reset()
                bump()
            }
        }
        thermalListener = listener
        pm.addOnThermalStatusChangedListener(listenerExecutor, listener)
    }

    fun stop() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val listener = thermalListener
            if (listener != null) {
                runCatching { powerManager?.removeOnThermalStatusChangedListener(listener) }
            }
        }
        thermalListener = null
        powerManager = null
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
