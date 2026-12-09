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
 * Returns null — contributing no effect node and zero cost — when the
 * settings are default or when no face geometry is available (detection
 * has not run yet, or no face was found on the representative frame).
 */
@UnstableApi
object BeautyGlEffectFactory {

    fun create(settings: BeautySettings, face: BeautyFaceUniforms?): GlEffect? {
        if (settings.isDefault) return null
        if (face == null || !face.present) return null
        return BeautyGlEffect(settings, face)
    }
}
