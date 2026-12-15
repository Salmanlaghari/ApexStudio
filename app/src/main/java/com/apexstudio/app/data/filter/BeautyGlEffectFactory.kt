package com.apexstudio.app.data.filter

import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.GlEffect
import com.apexstudio.app.domain.model.BeautySettings

/**
 * Single construction point for the beauty effect. The editor preview, the
 * transition preview and both export paths all call this factory, so a
 * non-default [BeautySettings] is rendered identically everywhere
 * (parity by construction).
 *
 * Returns null — contributing no effect node and zero cost — only when
 * the settings are default. When face detection has not run yet or found
 * no face, a centred fallback ellipse is used instead of dropping the
 * effect entirely: the shader's skin-chroma mask still gates the work to
 * skin-coloured pixels, so the user's sliders visibly apply in preview
 * and export rather than silently doing nothing (Prince, 14 Dec 2026:
 * "Nahin apply ho rahe videos per").
 */
@UnstableApi
object BeautyGlEffectFactory {

    /** Centred face ellipse used until/unless real geometry is detected. */
    val FALLBACK_FACE = BeautyFaceUniforms(
        present = true,
        bounds = floatArrayOf(0.22f, 0.28f, 0.78f, 0.88f),
        leftEye = floatArrayOf(0.40f, 0.64f),
        rightEye = floatArrayOf(0.60f, 0.64f)
    )

    fun create(
        settings: BeautySettings,
        face: BeautyFaceUniforms?,
        settingsProvider: (() -> BeautySettings)? = null
    ): GlEffect? {
        if (settings.isDefault) return null
        val geometry = face?.takeIf { it.present } ?: FALLBACK_FACE
        return BeautyGlEffect(settings, geometry, settingsProvider)
    }
}
