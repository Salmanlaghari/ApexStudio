package com.apexstudio.app.ui.screens.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.apexstudio.app.data.captions.CaptionFillerDetector
import com.apexstudio.app.data.magic.MagicStudioDesign
import com.apexstudio.app.ui.theme.ApexThemeOption
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.apexSettingsStore by preferencesDataStore(name = "apex_settings")

data class LocalCreatorProfile(
    val displayName: String = "Creator",
    val avatarId: String = "violet"
)

/**
 * Video defaults chosen in Settings. These are starting points only:
 * export quality/frame rate seed the editor's export settings when a
 * project opens (still changeable before exporting), preview quality
 * biases the preview-resolution policy, and the rest drive the
 * frame-step buttons, the Ultra Smooth HDR default look, and autosave.
 */
/** Editor layout choices the user set by hand (Prince, 12 Dec 2026):
 * timeline pane height from the draggable divider (null = compact
 * default) and whether the Move & size selection box is shown.
 * The box is MANUAL only — default off, never auto-appears. */
data class EditorLayoutPrefs(
    val timelinePaneHeightDp: Float? = null,
    val showTransformBox: Boolean = false
)

data class VideoSettingsPrefs(
    val defaultExportResolution: String = "1080P",
    val defaultExportFps: Int = 60,
    /** "Auto", "High", or "Balanced". */
    val previewQuality: String = "Auto",
    val ultraHdrDefault: Boolean = false,
    val showFrameStepButtons: Boolean = false,
    /** Next 3s preview button: default OFF (Prince, 14 Dec 2026), Settings se on karo. */
    val showNext3sButton: Boolean = false,
    val autosaveEnabled: Boolean = true,
    val autosaveIntervalSec: Int = 30,
    val slideshowPhotoSec: Int = 2,
    val slideshowZoom: Boolean = true
)

/**
 * Global ApexStudio watermark defaults (Settings > Watermark). Applied to the
 * open project so preview and export always agree. First run = ON with the
 * built-in "ApexStudio" PNG badge already selected (Prince, 2 Jan 2027); the
 * user can turn it off or pick any other design/position/size/animation.
 */
data class WatermarkPrefs(
    val enabled: Boolean = true,
    val pngDesignId: String = com.apexstudio.app.domain.model.WATERMARK_DEFAULT_PNG_DESIGN_ID,
    val position: String = com.apexstudio.app.domain.model.WatermarkPosition.TOP_RIGHT,
    val size: Float = 1f,
    val opacity: Float = 0.85f,
    val padding: Float = 0.05f,
    val animation: String = "fade",
    val animationDurationMs: Long = 1200L,
    val animationSpeed: Float = 1f
) {
    fun toSettings(
        base: com.apexstudio.app.domain.model.WatermarkSettings? = null
    ): com.apexstudio.app.domain.model.WatermarkSettings =
        com.apexstudio.app.domain.model.WatermarkSettings(
            enabled = enabled,
            presetId = com.apexstudio.app.domain.model.WATERMARK_DEFAULT_PRESET_ID,
            text = base?.text ?: com.apexstudio.app.domain.model.WATERMARK_DEFAULT_TEXT,
            customPngUri = base?.customPngUri,
            pngDesignId = pngDesignId,
            kind = com.apexstudio.app.domain.model.WatermarkKind.PNG,
            size = size,
            opacity = opacity,
            position = position,
            padding = padding,
            animation = animation,
            animationDurationMs = animationDurationMs,
            animationSpeed = animationSpeed
        ).sanitized()
}

/** Small persistent settings independent of the project store. */
object SettingsPreferences {
    private val themeKey = stringPreferencesKey("theme")
    private val captionFillerWordsKey = stringPreferencesKey("caption_filler_words")
    private val creatorDisplayNameKey = stringPreferencesKey("local_creator_name")
    private val creatorAvatarKey = stringPreferencesKey("local_creator_avatar")
    private val defaultExportResolutionKey = stringPreferencesKey("video_default_export_resolution")
    private val defaultExportFpsKey = intPreferencesKey("video_default_export_fps")
    private val previewQualityKey = stringPreferencesKey("video_preview_quality")
    private val ultraHdrDefaultKey = booleanPreferencesKey("video_ultra_hdr_default")
    private val showFrameStepButtonsKey = booleanPreferencesKey("video_show_frame_step_buttons")
    private val showNext3sButtonKey = booleanPreferencesKey("video_show_next_3s_button")
    private val autosaveEnabledKey = booleanPreferencesKey("video_autosave_enabled")
    private val autosaveIntervalSecKey = intPreferencesKey("video_autosave_interval_sec")
    private val slideshowPhotoSecKey = intPreferencesKey("video_slideshow_photo_sec")
    private val slideshowZoomKey = booleanPreferencesKey("video_slideshow_zoom")
    private val timelinePaneHeightKey = floatPreferencesKey("editor_timeline_pane_height_dp")
    private val showTransformBoxKey = booleanPreferencesKey("editor_show_transform_box")
    private val premiumChromeKey = booleanPreferencesKey("editor_premium_chrome")
    private val lowEndPerformanceModeKey = booleanPreferencesKey("editor_low_end_performance_mode")
    private val magicStudioDesignKey = stringPreferencesKey("magic_studio_design")
    /** Premium editor options: per-feature ON/OFF toggles that gate the editor tool entries. */
    private val premiumWatermarkKey = booleanPreferencesKey("premium_editor_watermark")
    private val premiumAiUpscaleKey = booleanPreferencesKey("premium_editor_ai_upscale")
    private val premiumBeatSyncKey = booleanPreferencesKey("premium_editor_beat_sync")
    private val premiumObjectTrackingKey = booleanPreferencesKey("premium_editor_object_tracking")
    private val premiumEffectsKey = booleanPreferencesKey("premium_editor_effects")
    private val premiumAnimationsKey = booleanPreferencesKey("premium_editor_animations")
    private val watermarkEnabledKey = booleanPreferencesKey("watermark_enabled")
    private val watermarkDesignKey = stringPreferencesKey("watermark_png_design")
    private val watermarkPositionKey = stringPreferencesKey("watermark_position")
    private val watermarkSizeKey = floatPreferencesKey("watermark_size")
    private val watermarkOpacityKey = floatPreferencesKey("watermark_opacity")
    private val watermarkPaddingKey = floatPreferencesKey("watermark_padding")
    private val watermarkAnimationKey = stringPreferencesKey("watermark_animation")
    private val watermarkAnimationDurationKey = intPreferencesKey("watermark_animation_duration_ms")
    private val watermarkAnimationSpeedKey = floatPreferencesKey("watermark_animation_speed")

    fun localCreatorProfile(context: Context): Flow<LocalCreatorProfile> =
        context.applicationContext.apexSettingsStore.data.catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }.map { preferences ->
            normalizeLocalCreatorProfile(
                LocalCreatorProfile(
                    displayName = preferences[creatorDisplayNameKey].orEmpty(),
                    avatarId = preferences[creatorAvatarKey].orEmpty()
                )
            )
        }

    suspend fun setLocalCreatorProfile(context: Context, profile: LocalCreatorProfile) {
        val normalized = normalizeLocalCreatorProfile(profile)
        context.applicationContext.apexSettingsStore.edit { preferences ->
            preferences[creatorDisplayNameKey] = normalized.displayName
            preferences[creatorAvatarKey] = normalized.avatarId
        }
    }

    /**
     * Replace control characters and invisible spacing marks in display names.
     * ZWNJ/ZWJ are intentionally preserved because they can shape scripts and emoji.
     */
    internal fun normalizeLocalCreatorProfile(profile: LocalCreatorProfile): LocalCreatorProfile =
        LocalCreatorProfile(
            displayName = profile.displayName
                .map { character ->
                    if (Character.isISOControl(character) || character == '\u200B' || character == '\uFEFF') ' '
                    else character
                }
                .joinToString("")
                .trim()
                .take(24)
                .ifBlank { "Creator" },
            avatarId = profile.avatarId.takeIf { it in LOCAL_AVATAR_IDS } ?: "violet"
        )

    fun theme(context: Context): Flow<ApexThemeOption> =
        context.applicationContext.apexSettingsStore.data.catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }.map { preferences ->
            ApexThemeOption.fromStoredValue(preferences[themeKey])
        }

    suspend fun setTheme(context: Context, theme: ApexThemeOption) {
        context.applicationContext.apexSettingsStore.edit { preferences ->
            preferences[themeKey] = theme.storedValue
        }
    }

    /** Filler vocabulary is app-wide, not stored in individual project files. */
    fun captionFillerWords(context: Context): Flow<List<String>> =
        context.applicationContext.apexSettingsStore.data.catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }.map { preferences ->
            preferences[captionFillerWordsKey]?.let { stored ->
                CaptionFillerDetector.normalizeList(stored.split('\n'))
            } ?: CaptionFillerDetector.defaultWords
        }

    suspend fun setCaptionFillerWords(context: Context, words: Iterable<String>) {
        val stored = CaptionFillerDetector.normalizeList(words).joinToString("\n")
        context.applicationContext.apexSettingsStore.edit { preferences ->
            preferences[captionFillerWordsKey] = stored
        }
    }

    fun videoSettings(context: Context): Flow<VideoSettingsPrefs> =
        context.applicationContext.apexSettingsStore.data.catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }.map { preferences ->
            val defaults = VideoSettingsPrefs()
            normalizeVideoSettings(
                VideoSettingsPrefs(
                    defaultExportResolution = preferences[defaultExportResolutionKey]
                        ?: defaults.defaultExportResolution,
                    defaultExportFps = preferences[defaultExportFpsKey]
                        ?: defaults.defaultExportFps,
                    previewQuality = preferences[previewQualityKey]
                        ?: defaults.previewQuality,
                    ultraHdrDefault = preferences[ultraHdrDefaultKey]
                        ?: defaults.ultraHdrDefault,
                    showFrameStepButtons = preferences[showFrameStepButtonsKey]
                        ?: defaults.showFrameStepButtons,
                    showNext3sButton = preferences[showNext3sButtonKey]
                        ?: defaults.showNext3sButton,
                    autosaveEnabled = preferences[autosaveEnabledKey]
                        ?: defaults.autosaveEnabled,
                    autosaveIntervalSec = preferences[autosaveIntervalSecKey]
                        ?: defaults.autosaveIntervalSec,
                    slideshowPhotoSec = preferences[slideshowPhotoSecKey]
                        ?: defaults.slideshowPhotoSec,
                    slideshowZoom = preferences[slideshowZoomKey]
                        ?: defaults.slideshowZoom
                )
            )
        }

    fun editorLayout(context: Context): Flow<EditorLayoutPrefs> =
        context.applicationContext.apexSettingsStore.data.catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }.map { preferences ->
            EditorLayoutPrefs(
                timelinePaneHeightDp = preferences[timelinePaneHeightKey]
                    ?.takeIf { it.isFinite() && it in 80f..1200f },
                showTransformBox = preferences[showTransformBoxKey] ?: false
            )
        }

    suspend fun setTimelinePaneHeightDp(context: Context, heightDp: Float?) {
        context.applicationContext.apexSettingsStore.edit { preferences ->
            if (heightDp == null || !heightDp.isFinite()) {
                preferences.remove(timelinePaneHeightKey)
            } else {
                preferences[timelinePaneHeightKey] = heightDp.coerceIn(80f, 1200f)
            }
        }
    }

    suspend fun setShowTransformBox(context: Context, show: Boolean) {
        context.applicationContext.apexSettingsStore.edit { preferences ->
            preferences[showTransformBoxKey] = show
        }
    }

    suspend fun toggleShowTransformBox(context: Context) {
        context.applicationContext.apexSettingsStore.edit { preferences ->
            preferences[showTransformBoxKey] = !(preferences[showTransformBoxKey] ?: false)
        }
    }

    suspend fun setDefaultExportResolution(context: Context, resolution: String) {
        val normalized = normalizeVideoSettings(
            VideoSettingsPrefs(defaultExportResolution = resolution)
        ).defaultExportResolution
        context.applicationContext.apexSettingsStore.edit { preferences ->
            preferences[defaultExportResolutionKey] = normalized
        }
    }

    suspend fun setDefaultExportFps(context: Context, fps: Int) {
        val normalized = normalizeVideoSettings(
            VideoSettingsPrefs(defaultExportFps = fps)
        ).defaultExportFps
        context.applicationContext.apexSettingsStore.edit { preferences ->
            preferences[defaultExportFpsKey] = normalized
        }
    }

    suspend fun setPreviewQuality(context: Context, quality: String) {
        val normalized = normalizeVideoSettings(
            VideoSettingsPrefs(previewQuality = quality)
        ).previewQuality
        context.applicationContext.apexSettingsStore.edit { preferences ->
            preferences[previewQualityKey] = normalized
        }
    }

    suspend fun setUltraHdrDefault(context: Context, enabled: Boolean) {
        context.applicationContext.apexSettingsStore.edit { preferences ->
            preferences[ultraHdrDefaultKey] = enabled
        }
    }

    suspend fun setShowFrameStepButtons(context: Context, enabled: Boolean) {
        context.applicationContext.apexSettingsStore.edit { preferences ->
            preferences[showFrameStepButtonsKey] = enabled
        }
    }

    suspend fun setShowNext3sButton(context: Context, enabled: Boolean) {
        context.applicationContext.apexSettingsStore.edit { preferences ->
            preferences[showNext3sButtonKey] = enabled
        }
    }

    suspend fun setAutosaveEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.apexSettingsStore.edit { preferences ->
            preferences[autosaveEnabledKey] = enabled
        }
    }

    suspend fun setAutosaveIntervalSec(context: Context, intervalSec: Int) {
        val normalized = normalizeVideoSettings(
            VideoSettingsPrefs(autosaveIntervalSec = intervalSec)
        ).autosaveIntervalSec
        context.applicationContext.apexSettingsStore.edit { preferences ->
            preferences[autosaveIntervalSecKey] = normalized
        }
    }

    suspend fun setSlideshowPhotoSec(context: Context, sec: Int) {
        val normalized = normalizeVideoSettings(
            VideoSettingsPrefs(slideshowPhotoSec = sec)
        ).slideshowPhotoSec
        context.applicationContext.apexSettingsStore.edit { preferences ->
            preferences[slideshowPhotoSecKey] = normalized
        }
    }

    suspend fun setSlideshowZoom(context: Context, enabled: Boolean) {
        context.applicationContext.apexSettingsStore.edit { preferences ->
            preferences[slideshowZoomKey] = enabled
        }
    }

    /**
     * Clamp stored/legacy values to the choices the Settings UI offers,
     * so a stale or hand-edited value can never seed an export or an
     * autosave loop with something the UI cannot display or undo.
     */
    internal fun normalizeVideoSettings(prefs: VideoSettingsPrefs): VideoSettingsPrefs =
        prefs.copy(
            defaultExportResolution = prefs.defaultExportResolution
                .takeIf { it in VIDEO_EXPORT_RESOLUTIONS } ?: "1080P",
            defaultExportFps = prefs.defaultExportFps
                .takeIf { it in VIDEO_EXPORT_FPS } ?: 60,
            previewQuality = prefs.previewQuality
                .takeIf { it in VIDEO_PREVIEW_QUALITIES } ?: "Auto",
            autosaveIntervalSec = prefs.autosaveIntervalSec
                .takeIf { it in VIDEO_AUTOSAVE_INTERVALS_SEC } ?: 30,
            slideshowPhotoSec = prefs.slideshowPhotoSec
                .takeIf { it in VIDEO_SLIDESHOW_PHOTO_SEC } ?: 2
        )

    /** Magic Studio presentation design. Default = Table (more grades in one glance). */
    fun magicStudioDesign(context: Context): Flow<MagicStudioDesign> =
        context.applicationContext.apexSettingsStore.data.catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }.map { preferences -> MagicStudioDesign.fromStoredValue(preferences[magicStudioDesignKey]) }

    suspend fun setMagicStudioDesign(context: Context, design: MagicStudioDesign) {
        context.applicationContext.apexSettingsStore.edit { preferences ->
            preferences[magicStudioDesignKey] = design.storedValue
        }
    }

    /**
     * Premium editor chrome (aurora header, glass transport, status chips,
     * compact dock). Default OFF: the shipped editor layout stays unchanged.
     * The flag only swaps chrome; the real preview player, VideoTimeline,
     * panels and Media3/export machinery are never replaced.
     */
    fun premiumChrome(context: Context): Flow<Boolean> =
        context.applicationContext.apexSettingsStore.data.catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }.map { preferences -> preferences[premiumChromeKey] ?: false }

    suspend fun setPremiumChrome(context: Context, enabled: Boolean) {
        context.applicationContext.apexSettingsStore.edit { preferences ->
            preferences[premiumChromeKey] = enabled
        }
    }

    /**
     * User-controlled Low-End Performance Mode (Kamzor Phone Mode). Default
     * OFF: the app never force-enables it from device RAM. When enabled it
     * only lightens preview rendering and tightens the preview cache budget;
     * export settings, saved effects and downloaded packs are untouched.
     */
    fun lowEndPerformanceMode(context: Context): Flow<Boolean> =
        context.applicationContext.apexSettingsStore.data.catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }.map { preferences -> preferences[lowEndPerformanceModeKey] ?: false }

    suspend fun setLowEndPerformanceMode(context: Context, enabled: Boolean) {
        context.applicationContext.apexSettingsStore.edit { preferences ->
            preferences[lowEndPerformanceModeKey] = enabled
        }
    }
  /** Premium Editor Options: watermark tool. Default ON for new installs. */
    fun premiumEditorWatermark(context: Context): Flow<Boolean> =
        context.applicationContext.apexSettingsStore.data.catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }.map { preferences -> preferences[premiumWatermarkKey] ?: true }

    suspend fun setPremiumEditorWatermark(context: Context, enabled: Boolean) {
        context.applicationContext.apexSettingsStore.edit { preferences ->
            preferences[premiumWatermarkKey] = enabled
        }
    }

    /** Global watermark choices (on/off, PNG design, position, size, animation). */
    fun watermarkPrefs(context: Context): Flow<WatermarkPrefs> =
        context.applicationContext.apexSettingsStore.data.catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }.map { p ->
            val defaults = WatermarkPrefs()
            WatermarkPrefs(
                enabled = p[watermarkEnabledKey] ?: defaults.enabled,
                pngDesignId = p[watermarkDesignKey]
                    ?.takeIf { it in com.apexstudio.app.domain.model.WatermarkPngDesigns.ids }
                    ?: defaults.pngDesignId,
                position = p[watermarkPositionKey]
                    ?.takeIf { it in com.apexstudio.app.domain.model.WatermarkPosition.all }
                    ?: defaults.position,
                size = (p[watermarkSizeKey] ?: defaults.size)
                    .coerceIn(com.apexstudio.app.domain.model.WatermarkSettings.SIZE_MIN, com.apexstudio.app.domain.model.WatermarkSettings.SIZE_MAX),
                opacity = (p[watermarkOpacityKey] ?: defaults.opacity).coerceIn(0f, 1f),
                padding = (p[watermarkPaddingKey] ?: defaults.padding).coerceIn(0f, 0.25f),
                animation = p[watermarkAnimationKey] ?: defaults.animation,
                animationDurationMs = (p[watermarkAnimationDurationKey] ?: defaults.animationDurationMs.toInt())
                    .toLong()
                    .coerceIn(com.apexstudio.app.domain.model.WatermarkSettings.ANIMATION_DURATION_MIN_MS, com.apexstudio.app.domain.model.WatermarkSettings.ANIMATION_DURATION_MAX_MS),
                animationSpeed = (p[watermarkAnimationSpeedKey] ?: defaults.animationSpeed)
                    .coerceIn(com.apexstudio.app.domain.model.WatermarkSettings.ANIMATION_SPEED_MIN, com.apexstudio.app.domain.model.WatermarkSettings.ANIMATION_SPEED_MAX)
            )
        }

    suspend fun setWatermarkEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.apexSettingsStore.edit { it[watermarkEnabledKey] = enabled }
    }

    suspend fun setWatermarkDesign(context: Context, designId: String) {
        context.applicationContext.apexSettingsStore.edit { it[watermarkDesignKey] = designId }
    }

    suspend fun setWatermarkPosition(context: Context, position: String) {
        context.applicationContext.apexSettingsStore.edit { it[watermarkPositionKey] = position }
    }

    suspend fun setWatermarkSize(context: Context, size: Float) {
        context.applicationContext.apexSettingsStore.edit { it[watermarkSizeKey] = size }
    }

    suspend fun setWatermarkOpacity(context: Context, opacity: Float) {
        context.applicationContext.apexSettingsStore.edit { it[watermarkOpacityKey] = opacity }
    }

    suspend fun setWatermarkPadding(context: Context, padding: Float) {
        context.applicationContext.apexSettingsStore.edit { it[watermarkPaddingKey] = padding }
    }

    suspend fun setWatermarkAnimation(context: Context, animation: String) {
        context.applicationContext.apexSettingsStore.edit { it[watermarkAnimationKey] = animation }
    }

    /** Premium Editor Options: AI upscale. Default ON. */
    fun premiumEditorAiUpscale(context: Context): Flow<Boolean> =
        context.applicationContext.apexSettingsStore.data.catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }.map { preferences -> preferences[premiumAiUpscaleKey] ?: true }

    suspend fun setPremiumEditorAiUpscale(context: Context, enabled: Boolean) {
        context.applicationContext.apexSettingsStore.edit { preferences ->
            preferences[premiumAiUpscaleKey] = enabled
        }
    }

    /** Premium Editor Options: beat sync. Default ON. */
    fun premiumEditorBeatSync(context: Context): Flow<Boolean> =
        context.applicationContext.apexSettingsStore.data.catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }.map { preferences -> preferences[premiumBeatSyncKey] ?: true }

    suspend fun setPremiumEditorBeatSync(context: Context, enabled: Boolean) {
        context.applicationContext.apexSettingsStore.edit { preferences ->
            preferences[premiumBeatSyncKey] = enabled
        }
    }

    /** Premium Editor Options: object tracking. Default ON. */
    fun premiumEditorObjectTracking(context: Context): Flow<Boolean> =
        context.applicationContext.apexSettingsStore.data.catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }.map { preferences -> preferences[premiumObjectTrackingKey] ?: true }

    suspend fun setPremiumEditorObjectTracking(context: Context, enabled: Boolean) {
        context.applicationContext.apexSettingsStore.edit { preferences ->
            preferences[premiumObjectTrackingKey] = enabled
        }
    }

    /** Premium Editor Options: premium effects/filters. Default ON. */
    fun premiumEditorEffects(context: Context): Flow<Boolean> =
        context.applicationContext.apexSettingsStore.data.catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }.map { preferences -> preferences[premiumEffectsKey] ?: true }

    suspend fun setPremiumEditorEffects(context: Context, enabled: Boolean) {
        context.applicationContext.apexSettingsStore.edit { preferences ->
            preferences[premiumEffectsKey] = enabled
        }
    }

    /** Premium Editor Options: premium animations. Default ON. */
    fun premiumEditorAnimations(context: Context): Flow<Boolean> =
        context.applicationContext.apexSettingsStore.data.catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }.map { preferences -> preferences[premiumAnimationsKey] ?: true }

    suspend fun setPremiumEditorAnimations(context: Context, enabled: Boolean) {
        context.applicationContext.apexSettingsStore.edit { preferences ->
            preferences[premiumAnimationsKey] = enabled
        }
    }

    private val VIDEO_EXPORT_RESOLUTIONS = setOf("720P", "1080P", "1440P", "4K")
    private val VIDEO_EXPORT_FPS = setOf(24, 30, 60)
    private val VIDEO_PREVIEW_QUALITIES = setOf("Auto", "High", "Balanced", "720P", "540P")
    private val VIDEO_AUTOSAVE_INTERVALS_SEC = setOf(15, 30, 60)
    private val VIDEO_SLIDESHOW_PHOTO_SEC = setOf(1, 2, 3, 5)

    private val LOCAL_AVATAR_IDS = setOf("violet", "cyan", "amber")
}

/** In-app privacy summary. Full policy: https://salmanlaghari.github.io/apexstudio/privacy/ */
object SettingsPolicyCopy {
    data class Section(val title: String, val body: String)

    val sections = listOf(
        Section(
            "Media and projects",
            "Projects and editing data are stored in app-private on-device storage. ApexStudio uses Android's system media picker for media you choose; editing and effects operate on selected media on your device. Exports are written to an Android media destination when you choose to export. Cached previews, downloaded packs, recordings, and crash diagnostics may also be stored locally. Camera and microphone are used only when you choose camera/AR or recording features."
        ),
        Section(
            "Account and Community",
            "Browsing Community presets needs no account. To download, like, upload, report or block, you sign in with Google; Firebase Authentication and Cloud Firestore (Google) then store your account ID, display name, email address, your uploaded preset data, likes, blocks and reports so Community can work and be moderated. Uploads are checked before they appear for everyone, and any Community item can be reported or its creator blocked inside the app. Delete your account and this data any time in Settings → Delete account, or request deletion at https://salmanlaghari.github.io/apexstudio/delete-account/."
        ),
        Section(
            "Network and optional services",
            "If you use the music library, ApexStudio requests catalog information and may download tracks from Jamendo. Free stock photos and videos come from Openverse and Wikimedia. If you browse or download optional content packs or models, it fetches the catalog from GitHub and the selected pack from its published host (such as Hugging Face). The optional AR Camera Kit uses Snap's SDK and camera access when you choose that feature; review the provider's current privacy information. These services receive ordinary connection metadata (such as your IP address). Data is sent over encrypted connections (HTTPS)."
        ),
        Section(
            "Sharing, backups, and retention",
            "The optional creator name and avatar in the dashboard profile are stored locally and are not synced. There is no project-sync feature: projects stay on your device until you delete them or clear app data; exports and other files may need to be removed separately using Android. Android device backup and transfer behavior can depend on your device and system settings. Community data is kept while your account exists and is deleted when you delete your account; reports may be kept where needed for safety or legal reasons."
        ),
        Section(
            "AI and third-party components",
            "Editing effects, face/person detection, captions and translation run on your device with bundled or downloaded models; no prompt-based generative AI service or cloud media-generation endpoint is used. Optional third-party components and future app versions may have different data practices, so this summary is not a substitute for reviewing their disclosures."
        ),
        Section(
            "Questions",
            "For privacy questions, contact laghariprince2@gmail.com. The full public privacy-policy URL is https://salmanlaghari.github.io/apexstudio/privacy/ and the Play Console Data safety declarations are kept matching the shipped app, SDKs, optional features, and actual data flows."
        )
    )
}
