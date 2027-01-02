package com.apexstudio.app.ui.screens.settings

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Camera
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.apexstudio.app.BuildConfig
import com.apexstudio.app.data.auth.AuthRepository
import com.apexstudio.app.data.auth.DeleteAccountResult
import com.apexstudio.app.data.cache.CacheBudgetManager
import com.apexstudio.app.data.cache.PerformanceCacheManager
import com.apexstudio.app.data.magic.MagicStudioDesign
import com.apexstudio.app.data.packs.download.PackManifestRepo
import com.apexstudio.app.data.export.WatermarkPngBitmapStore
import com.apexstudio.app.data.preview.PreviewQualityOptions
import com.apexstudio.app.data.social.SocialLink
import com.apexstudio.app.data.social.SocialLinks
import com.apexstudio.app.domain.model.WatermarkAnimation
import com.apexstudio.app.domain.model.WatermarkPosition
import com.apexstudio.app.domain.model.WatermarkPngDesigns
import com.apexstudio.app.domain.model.WatermarkSettings
import com.apexstudio.app.ui.components.AppTopBar
import com.apexstudio.app.ui.components.BuildIdentity
import com.apexstudio.app.ui.components.BuildIdentityDialog
import com.apexstudio.app.ui.components.GlassCard
import com.apexstudio.app.ui.theme.ApexPalette
import com.apexstudio.app.ui.theme.ApexThemeOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SUPPORT_EMAIL = "laghariprince2@gmail.com"
const val PRIVACY_POLICY_URL = "https://salmanlaghari.github.io/apexstudio/privacy/"
const val DELETE_ACCOUNT_URL = "https://salmanlaghari.github.io/apexstudio/delete-account/"

private enum class ContactTopic(val title: String, val subject: String, val prompt: String) {
    REPORT("Report a problem", "ApexStudio issue report", "Describe what happened and the steps to reproduce it."),
    SUGGESTION("Suggestions", "ApexStudio suggestion", "Tell us what you would like to see in ApexStudio.")
}

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenPacks: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val themeFlow = remember(context) { SettingsPreferences.theme(context) }
    val activeTheme by themeFlow.collectAsState(initial = ApexThemeOption.default)
    val videoSettingsFlow = remember(context) { SettingsPreferences.videoSettings(context) }
    val videoPrefs by videoSettingsFlow.collectAsState(initial = VideoSettingsPrefs())
    val premiumChromeFlow = remember(context) { SettingsPreferences.premiumChrome(context) }
    val premiumChrome by premiumChromeFlow.collectAsState(initial = false)
    val premiumWatermarkFlow = remember(context) { SettingsPreferences.premiumEditorWatermark(context) }
    val premiumWatermark by premiumWatermarkFlow.collectAsState(initial = true)
    val premiumAiUpscaleFlow = remember(context) { SettingsPreferences.premiumEditorAiUpscale(context) }
    val premiumAiUpscale by premiumAiUpscaleFlow.collectAsState(initial = true)
    val premiumBeatSyncFlow = remember(context) { SettingsPreferences.premiumEditorBeatSync(context) }
    val premiumBeatSync by premiumBeatSyncFlow.collectAsState(initial = true)
    val premiumObjectTrackingFlow = remember(context) { SettingsPreferences.premiumEditorObjectTracking(context) }
    val premiumObjectTracking by premiumObjectTrackingFlow.collectAsState(initial = true)
    val premiumEffectsFlow = remember(context) { SettingsPreferences.premiumEditorEffects(context) }
    val premiumEffects by premiumEffectsFlow.collectAsState(initial = true)
    val premiumAnimationsFlow = remember(context) { SettingsPreferences.premiumEditorAnimations(context) }
    val premiumAnimations by premiumAnimationsFlow.collectAsState(initial = true)
    val magicDesignFlow = remember(context) { SettingsPreferences.magicStudioDesign(context) }
    val magicDesign by magicDesignFlow.collectAsState(initial = MagicStudioDesign.TABLE)
    val lowEndModeFlow = remember(context) { SettingsPreferences.lowEndPerformanceMode(context) }
    val lowEndMode by lowEndModeFlow.collectAsState(initial = false)
    val watermarkPrefsFlow = remember(context) { SettingsPreferences.watermarkPrefs(context) }
    val watermarkPrefs by watermarkPrefsFlow.collectAsState(initial = WatermarkPrefs())
    var cacheUsageBytes by remember { mutableStateOf<Long?>(null) }
    var cacheMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(lowEndMode) {
        cacheUsageBytes = withContext(Dispatchers.IO) {
            PerformanceCacheManager.usageBytes(context.applicationContext)
        }
    }
    var showBuildIdentity by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var showPolicy by remember { mutableStateOf(false) }
    var showThemes by remember { mutableStateOf(false) }
    var showDeleteAccount by remember { mutableStateOf(false) }
    var deleteBusy by remember { mutableStateOf(false) }
    var deleteMessage by remember { mutableStateOf<String?>(null) }
    var fallbackTopic by remember { mutableStateOf<ContactTopic?>(null) }

    if (showBuildIdentity) BuildIdentityDialog(onDismiss = { showBuildIdentity = false })
    if (showAbout) {
        AboutDialog(
            onDismiss = { showAbout = false },
            onBuildDetails = {
                showAbout = false
                showBuildIdentity = true
            }
        )
    }
    if (showPolicy) PolicyDialog(onDismiss = { showPolicy = false })
    if (showDeleteAccount) {
        DeleteAccountDialog(
            busy = deleteBusy,
            onDismiss = { if (!deleteBusy) showDeleteAccount = false },
            onConfirm = {
                deleteBusy = true
                scope.launch {
                    val result = AuthRepository().deleteAccount(context)
                    deleteBusy = false
                    showDeleteAccount = false
                    deleteMessage = when (result) {
                        DeleteAccountResult.Ok ->
                            "Your ApexStudio account and Community data have been deleted."
                        is DeleteAccountResult.Error -> result.message
                    }
                }
            }
        )
    }
    deleteMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { deleteMessage = null },
            title = { Text("Delete account") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = { deleteMessage = null }) { Text("OK") }
            }
        )
    }
    if (showThemes) {
        ThemeDialog(
            selected = activeTheme,
            onDismiss = { showThemes = false },
            onSelect = { choice ->
                scope.launch { SettingsPreferences.setTheme(context, choice) }
                showThemes = false
            }
        )
    }
    fallbackTopic?.let { topic ->
        EmailFallbackDialog(
            topic = topic,
            onDismiss = { fallbackTopic = null },
            onCopyAddress = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                if (clipboard != null) {
                    clipboard.setPrimaryClip(ClipData.newPlainText("Support email", SUPPORT_EMAIL))
                }
                Toast.makeText(
                    context,
                    if (clipboard != null) "Email address copied" else "Email: $SUPPORT_EMAIL",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    val launchEmail: (ContactTopic) -> Unit = { topic ->
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:$SUPPORT_EMAIL")
            putExtra(Intent.EXTRA_SUBJECT, topic.subject)
            putExtra(Intent.EXTRA_TEXT, topic.prompt)
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            fallbackTopic = topic
        } catch (_: SecurityException) {
            fallbackTopic = topic
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
    ) {
        AppTopBar(
            title = "Settings",
            subtitle = "ApexStudio • v${BuildConfig.VERSION_NAME}",
            onBack = onBack
        )
        Spacer(Modifier.height(4.dp))

        GlassCard(
            modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
            cornerRadius = 22.dp
        ) {
            Column {
                SettingsSectionTitle("Diagnostics & storage")
                Spacer(Modifier.height(8.dp))
                SettingsRow(
                    icon = Icons.Default.BugReport,
                    title = "View Crash Log",
                    subtitle = "Open crash diagnostics stored on this device",
                    tint = ApexPalette.Danger,
                    onClick = onOpenDiagnostics
                )
                Spacer(Modifier.height(8.dp))
                SettingsRow(
                    icon = Icons.Default.CloudDownload,
                    title = "Downloadable Packs",
                    subtitle = "Browse filters, effects and models",
                    tint = MaterialTheme.colorScheme.secondary,
                    onClick = onOpenPacks
                )
                Spacer(Modifier.height(8.dp))
                SettingsRow(
                    icon = Icons.Default.Storage,
                    title = "Storage & privacy",
                    subtitle = "What is stored and where it connects",
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = { showPolicy = true }
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        GlassCard(
            modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
            cornerRadius = 22.dp
        ) {
            Column {
                SettingsSectionTitle("Appearance")
                Spacer(Modifier.height(8.dp))
                SettingsRow(
                    icon = Icons.Default.Palette,
                    title = "Themes",
                    subtitle = activeTheme.displayName,
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = { showThemes = true }
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        GlassCard(
            modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
            cornerRadius = 22.dp
        ) {
            Column {
                SettingsSectionTitle("Magic Studio design")
                Spacer(Modifier.height(8.dp))
                Text(
                    "Choose how Magic Studio grades are displayed.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(MagicStudioDesign.CARDS, MagicStudioDesign.TABLE).forEach { option ->
                        val selected = option == magicDesign
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                                .border(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(50))
                                .clickable { scope.launch { SettingsPreferences.setMagicStudioDesign(context, option) } }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                                .testTag("settings-magic-design-" + option.storedValue),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                option.storedValue.replaceFirstChar { it.uppercase() },
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        GlassCard(
            modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
            cornerRadius = 22.dp
        ) {
            Column {
                SettingsSectionTitle("Video")
                Spacer(Modifier.height(8.dp))

                VideoChoiceRow(
                    title = "Default export quality",
                    subtitle = "New exports start at this quality. You can still change it before exporting.",
                    options = listOf("720P", "1080P", "1440P", "4K"),
                    selected = videoPrefs.defaultExportResolution,
                    testTagPrefix = "settings-export-resolution",
                    onSelect = { choice ->
                        scope.launch { SettingsPreferences.setDefaultExportResolution(context, choice) }
                    }
                )
                Spacer(Modifier.height(14.dp))

                VideoChoiceRow(
                    title = "Default frame rate",
                    subtitle = "60 fps looks smoother. 24 fps looks more like a film and makes smaller files.",
                    options = listOf("24", "30", "60"),
                    selected = videoPrefs.defaultExportFps.toString(),
                    testTagPrefix = "settings-export-fps",
                    onSelect = { choice ->
                        scope.launch {
                            SettingsPreferences.setDefaultExportFps(context, choice.toInt())
                        }
                    }
                )
                Spacer(Modifier.height(14.dp))

                VideoToggleRow(
                    title = "Ultra Smooth HDR look by default",
                    subtitle = "When you open a project with no colour changes yet, the bright " +
                        "HDR-style look is applied for you and exports default to 60 fps. " +
                        "Colour changes you made yourself are never overwritten.",
                    checked = videoPrefs.ultraHdrDefault,
                    testTag = "settings-ultra-hdr-default",
                    onCheckedChange = { enabled ->
                        scope.launch { SettingsPreferences.setUltraHdrDefault(context, enabled) }
                    }
                )
                Spacer(Modifier.height(14.dp))

                VideoToggleRow(
                    title = "Frame-step buttons",
                    subtitle = "Show the −1 frame and +1 frame buttons next to the play button, " +
                        "for moving one frame at a time. Press and hold to keep stepping.",
                    checked = videoPrefs.showFrameStepButtons,
                    testTag = "settings-frame-step-buttons",
                    onCheckedChange = { enabled ->
                        scope.launch { SettingsPreferences.setShowFrameStepButtons(context, enabled) }
                    }
                )
                Spacer(Modifier.height(14.dp))

                VideoToggleRow(
                    title = "Next 3s button",
                    subtitle = "Video screen par upar Next 3s button dikhao. Default band hai — " +
                        "screen saaf rehti hai; chahiye to yahan se on karo.",
                    checked = videoPrefs.showNext3sButton,
                    testTag = "settings-next-3s-button",
                    onCheckedChange = { enabled ->
                        scope.launch { SettingsPreferences.setShowNext3sButton(context, enabled) }
                    }
                )
                Spacer(Modifier.height(14.dp))

                VideoToggleRow(
                    title = "Premium editor layout",
                    subtitle = "Compact aurora header with Fit / Cover / Compare beside Export, " +
                        "glass transport, transition status and the compact tool dock. " +
                        "Your real preview, timeline, panels and exports stay exactly the same.",
                    checked = premiumChrome,
                    testTag = "settings-premium-chrome",
                    onCheckedChange = { enabled ->
                        scope.launch { SettingsPreferences.setPremiumChrome(context, enabled) }
                    }
                )
                Spacer(Modifier.height(14.dp))

                VideoToggleRow(
                    title = "Autosave",
                    subtitle = "Save your project automatically while you edit.",
                    checked = videoPrefs.autosaveEnabled,
                    testTag = "settings-autosave",
                    onCheckedChange = { enabled ->
                        scope.launch { SettingsPreferences.setAutosaveEnabled(context, enabled) }
                    }
                )
                Spacer(Modifier.height(8.dp))
                VideoChoiceRow(
                    title = "Save every",
                    subtitle = if (videoPrefs.autosaveEnabled) {
                        "How often autosave runs."
                    } else {
                        "Turn autosave on to use this."
                    },
                    options = listOf("15s", "30s", "60s"),
                    selected = "${videoPrefs.autosaveIntervalSec}s",
                    testTagPrefix = "settings-autosave-interval",
                    enabled = videoPrefs.autosaveEnabled,
                    onSelect = { choice ->
                        scope.launch {
                            SettingsPreferences.setAutosaveIntervalSec(
                                context,
                                choice.removeSuffix("s").toInt()
                            )
                        }
                    }
                )
                Spacer(Modifier.height(14.dp))

                VideoChoiceRow(
                    title = "Slideshow photo time",
                    subtitle = "How long each photo stays on screen in slideshow templates.",
                    options = listOf("1s", "2s", "3s", "5s"),
                    selected = "${videoPrefs.slideshowPhotoSec}s",
                    testTagPrefix = "settings-slideshow-photo-time",
                    onSelect = { choice ->
                        scope.launch {
                            SettingsPreferences.setSlideshowPhotoSec(
                                context,
                                choice.removeSuffix("s").toInt()
                            )
                        }
                    }
                )
                Spacer(Modifier.height(14.dp))

                VideoToggleRow(
                    title = "Slideshow zoom",
                    subtitle = "Slowly zoom in on each photo in slideshow templates.",
                    checked = videoPrefs.slideshowZoom,
                    testTag = "settings-slideshow-zoom",
                    onCheckedChange = { enabled ->
                        scope.launch { SettingsPreferences.setSlideshowZoom(context, enabled) }
                    }
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        GlassCard(
            modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
            cornerRadius = 22.dp
        ) {
            Column {
                SettingsSectionTitle("Performance")
                Spacer(Modifier.height(8.dp))
                Text(
                    "Low-End Performance Mode (Kamzor Phone Mode) lightens preview rendering, " +
                        "uses a smaller cache, and runs RAM/storage checks before export. " +
                        "Export keeps your chosen resolution/quality and saved effect settings. " +
                        "It is manual and remembered across restarts.",
                )
                Spacer(Modifier.height(14.dp))
                SettingsSectionTitle("Watermark")
                Text(
                    "ApexStudio PNG watermark shown in the preview and baked into every export. " +
                        "A default PNG design is already selected; pick any design, position and size below. " +
                        "Sharing through Android's share sheet removes it for that export only.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                VideoToggleRow(
                    title = "Watermark on",
                    subtitle = if (watermarkPrefs.enabled) {
                        "PNG design selected: ${watermarkPrefs.pngDesignId.removePrefix("png_")}"
                    } else {
                        "Watermark is off: nothing is drawn or exported."
                    },
                    checked = watermarkPrefs.enabled,
                    testTag = "settings-watermark-enabled",
                    onCheckedChange = { enabled ->
                        scope.launch { SettingsPreferences.setWatermarkEnabled(context, enabled) }
                    }
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "PNG design",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(WatermarkPngDesigns.all, key = { it.id }) { design ->
                        val selected = watermarkPrefs.pngDesignId == design.id
                        Column(
                            modifier = Modifier
                                .width(104.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(
                                    if (selected) 2.dp else 1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    scope.launch { SettingsPreferences.setWatermarkDesign(context, design.id) }
                                }
                                .padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            val previewBmp = remember(design.id) {
                                WatermarkPngBitmapStore.bitmap(context, design)
                            }
                            if (previewBmp != null) {
                                Image(
                                    bitmap = previewBmp.asImageBitmap(),
                                    contentDescription = design.label,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxWidth().height(34.dp)
                                )
                            }
                            Text(
                                text = design.label + if (selected) " ✓" else "",
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Position",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WatermarkPosition.all.forEach { pos ->
                        val selected = watermarkPrefs.position == pos
                        val shortLabel = when (pos) {
                            WatermarkPosition.TOP_LEFT -> "Top L"
                            WatermarkPosition.TOP_RIGHT -> "Top R"
                            WatermarkPosition.BOTTOM_LEFT -> "Bottom L"
                            WatermarkPosition.BOTTOM_RIGHT -> "Bottom R"
                            else -> "Centre"
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable {
                                    scope.launch { SettingsPreferences.setWatermarkPosition(context, pos) }
                                }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = shortLabel,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Size",
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.width(64.dp)
                    )
                    Slider(
                        value = watermarkPrefs.size,
                        onValueChange = { v ->
                            scope.launch { SettingsPreferences.setWatermarkSize(context, v) }
                        },
                        valueRange = WatermarkSettings.SIZE_MIN..WatermarkSettings.SIZE_MAX,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "%.2fx".format(watermarkPrefs.size),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.width(44.dp)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Opacity",
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.width(64.dp)
                    )
                    Slider(
                        value = watermarkPrefs.opacity,
                        onValueChange = { v ->
                            scope.launch { SettingsPreferences.setWatermarkOpacity(context, v) }
                        },
                        valueRange = WatermarkSettings.OPACITY_MIN..WatermarkSettings.OPACITY_MAX,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "${(watermarkPrefs.opacity * 100).toInt()}%",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.width(44.dp)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Padding",
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.width(64.dp)
                    )
                    Slider(
                        value = watermarkPrefs.padding,
                        onValueChange = { v ->
                            scope.launch { SettingsPreferences.setWatermarkPadding(context, v) }
                        },
                        valueRange = WatermarkSettings.PADDING_MIN..WatermarkSettings.PADDING_MAX,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "${(watermarkPrefs.padding * 100).toInt()}%",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.width(44.dp)
                    )
                }
                Text(
                    "Animation",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(WatermarkAnimation.entries.toList()) { anim ->
                        val id = anim.name.lowercase()
                        val selected = watermarkPrefs.animation.equals(id, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable {
                                    scope.launch { SettingsPreferences.setWatermarkAnimation(context, id) }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = anim.label(),
                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                SettingsSectionTitle("Premium editor options")
                Text(
                    "Turn editor features on or off. Off hides/disables that tool in the editor; " +
                        "nothing is deleted and you can turn it back on anytime.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                VideoToggleRow(
                    title = "Low-End Performance Mode (Kamzor Phone Mode)",
                    subtitle = "ON: reduced preview resolution, lighter preview effects, a smaller " +
                        "preview cache, and export preflight warnings. OFF: current preview settings. " +
                        "The app never turns this on for you.",
                    checked = lowEndMode,
                    testTag = "settings-low-end-performance-mode",
                    onCheckedChange = { enabled ->
                        scope.launch {
                            SettingsPreferences.setLowEndPerformanceMode(context, enabled)
                            if (enabled) {
                                val result = withContext(Dispatchers.IO) {
                                    PerformanceCacheManager.enforceLowEndLimit(context.applicationContext)
                                }
                                cacheUsageBytes = withContext(Dispatchers.IO) {
                                    PerformanceCacheManager.usageBytes(context.applicationContext)
                                }
                                cacheMessage = if (result.evictedFiles > 0) {
                                    "Preview cache trimmed to ${PackManifestRepo.formatSize(result.afterBytes)} " +
                                        "(low-end limit ${PackManifestRepo.formatSize(result.limitBytes)})."
                                } else {
                                    "Preview cache is within the low-end limit " +
                                        "(${PackManifestRepo.formatSize(result.limitBytes)})."
                                }
                            } else {
                                cacheMessage = "Low-End Performance Mode is off. Normal preview and cache limits are back."
                            }
                        }
                    }
                )
                Spacer(Modifier.height(14.dp))
                VideoChoiceRow(
                    title = "Preview resolution",
                    subtitle = if (lowEndMode) {
                        "Low-End Auto is a 540p baseline; choose 720p or 540p manually. " +
                            "Export resolution is never changed."
                    } else {
                        "Auto follows your phone. High is 720p, Balanced is 540p. " +
                            "Export resolution is never changed."
                    },
                    options = PreviewQualityOptions.options(lowEndMode),
                    selected = PreviewQualityOptions.canonical(videoPrefs.previewQuality, lowEndMode),
                    testTagPrefix = "settings-preview-resolution",
                    onSelect = { choice ->
                        scope.launch { SettingsPreferences.setPreviewQuality(context, choice) }
                    }
                )
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Preview cache",
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            if (cacheUsageBytes == null) {
                                "Checking cache usage…"
                            } else {
                                val limitBytes = if (lowEndMode) {
                                    CacheBudgetManager.LOW_END_CACHE_LIMIT_BYTES
                                } else {
                                    CacheBudgetManager.DEFAULT_CACHE_LIMIT_BYTES
                                }
                                "${PackManifestRepo.formatSize(cacheUsageBytes!!)} used of " +
                                    PackManifestRepo.formatSize(limitBytes) +
                                    if (lowEndMode) " low-end limit" else " normal limit"
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                        cacheMessage?.let {
                            Text(
                                it,
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    TextButton(
                        onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    PerformanceCacheManager.clean(context.applicationContext)
                                }
                                cacheUsageBytes = withContext(Dispatchers.IO) {
                                    PerformanceCacheManager.usageBytes(context.applicationContext)
                                }
                                cacheMessage = "Preview cache cleaned."
                            }
                        },
                        enabled = cacheUsageBytes != null
                    ) {
                        Text("Clean")
                    }
                }

                PremiumEditorToggleRow(
                    title = "Watermark",
                    subtitle = "Text / PNG / custom watermark layer on the video.",
                    checked = premiumWatermark,
                    testTag = "settings-premium-watermark",
                    onCheckedChange = { enabled ->
                        scope.launch { SettingsPreferences.setPremiumEditorWatermark(context, enabled) }
                    }
                )
                Spacer(Modifier.height(10.dp))
                PremiumEditorToggleRow(
                    title = "AI Upscale",
                    subtitle = "2× / 4× client-side or 3× ESPCN AI upscale of a video clip.",
                    checked = premiumAiUpscale,
                    testTag = "settings-premium-ai-upscale",
                    onCheckedChange = { enabled ->
                        scope.launch { SettingsPreferences.setPremiumEditorAiUpscale(context, enabled) }
                    }
                )
                Spacer(Modifier.height(10.dp))
                PremiumEditorToggleRow(
                    title = "Beat Sync",
                    subtitle = "Audio beat analysis, snap-to-beat and auto-cut at beats.",
                    checked = premiumBeatSync,
                    testTag = "settings-premium-beat-sync",
                    onCheckedChange = { enabled ->
                        scope.launch { SettingsPreferences.setPremiumEditorBeatSync(context, enabled) }
                    }
                )
                Spacer(Modifier.height(10.dp))
                PremiumEditorToggleRow(
                    title = "Object Tracking",
                    subtitle = "Track a sticker/object across frames with keyframes.",
                    checked = premiumObjectTracking,
                    testTag = "settings-premium-object-tracking",
                    onCheckedChange = { enabled ->
                        scope.launch { SettingsPreferences.setPremiumEditorObjectTracking(context, enabled) }
                    }
                )
                Spacer(Modifier.height(10.dp))
                PremiumEditorToggleRow(
                    title = "Premium effects",
                    subtitle = "Premium LUTs, filters and colour effects.",
                    checked = premiumEffects,
                    testTag = "settings-premium-effects",
                    onCheckedChange = { enabled ->
                        scope.launch { SettingsPreferences.setPremiumEditorEffects(context, enabled) }
                    }
                )
                Spacer(Modifier.height(10.dp))
                PremiumEditorToggleRow(
                    title = "Premium animations",
                    subtitle = "Premium text/sticker animations and transitions.",
                    checked = premiumAnimations,
                    testTag = "settings-premium-animations",
                    onCheckedChange = { enabled ->
                        scope.launch { SettingsPreferences.setPremiumEditorAnimations(context, enabled) }
                    }
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        GlassCard(
            modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
            cornerRadius = 22.dp
        ) {
            Column {
                AdminSupportSection()
            }
        }

        Spacer(Modifier.height(14.dp))

        GlassCard(
            modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
            cornerRadius = 22.dp
        ) {
            Column {
                SettingsSectionTitle("About & support")
                Spacer(Modifier.height(8.dp))
                SettingsRow(
                    icon = Icons.Default.PrivacyTip,
                    title = "Policy",
                    subtitle = "Privacy and data handling",
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = { showPolicy = true }
                )
                Spacer(Modifier.height(8.dp))
                SettingsRow(
                    icon = Icons.Default.Info,
                    title = "About ApexStudio",
                    subtitle = "Installed build ${BuildIdentity.shortCommit}",
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = { showAbout = true }
                )
                Spacer(Modifier.height(8.dp))
                SettingsRow(
                    icon = Icons.Default.BugReport,
                    title = "Report a problem",
                    subtitle = SUPPORT_EMAIL,
                    tint = ApexPalette.Danger,
                    onClick = { launchEmail(ContactTopic.REPORT) }
                )
                Spacer(Modifier.height(8.dp))
                SettingsRow(
                    icon = Icons.Default.Lightbulb,
                    title = "Suggestions",
                    subtitle = SUPPORT_EMAIL,
                    tint = MaterialTheme.colorScheme.secondary,
                    onClick = { launchEmail(ContactTopic.SUGGESTION) }
                )
                Spacer(Modifier.height(8.dp))
                SettingsRow(
                    icon = Icons.Default.DeleteForever,
                    title = "Delete account",
                    subtitle = "Delete your Community account and its data",
                    tint = ApexPalette.Danger,
                    onClick = { showDeleteAccount = true }
                )
            }
        }

        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun SettingsSectionTitle(title: String) {
    Text(
        title,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun AboutDialog(onDismiss: () -> Unit, onBuildDetails: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("About ApexStudio") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("A mobile video editor for trimming, arranging and styling media you choose.")
                Text("Version ${BuildConfig.VERSION_NAME} • Build ${BuildIdentity.shortCommit}")
                Text("Editing features work on selected media. Optional music, content-pack and AR features may use third-party services; see Policy for details.")
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = { TextButton(onClick = onBuildDetails) { Text("Build details") } }
    )
}

@Composable
private fun PolicyDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Privacy policy") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SettingsPolicyCopy.sections.forEach { section ->
                    Text(section.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(section.body, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = {
            val context = LocalContext.current
            TextButton(onClick = {
                try {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY_URL))
                    )
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(
                        context,
                        "No browser found. Policy: $PRIVACY_POLICY_URL",
                        Toast.LENGTH_LONG
                    ).show()
                } catch (_: SecurityException) {
                    Toast.makeText(
                        context,
                        "Could not open browser. Policy: $PRIVACY_POLICY_URL",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }) { Text("Open online") }
        }
    )
}

@Composable
private fun DeleteAccountDialog(
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete your account?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "This permanently deletes your ApexStudio Community account, " +
                        "your uploaded presets, likes, blocks and reports. " +
                        "This cannot be undone."
                )
                Text(
                    "Projects and exported videos stored on this phone are not " +
                        "account data and will stay on the device. Delete them " +
                        "in the app or clear app data to remove them."
                )
                Text(
                    "You can also request deletion without the app: " +
                        DELETE_ACCOUNT_URL
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !busy) {
                Text(if (busy) "Deleting…" else "Delete account")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") }
        }
    )
}

@Composable
private fun ThemeDialog(
    selected: ApexThemeOption,
    onDismiss: () -> Unit,
    onSelect: (ApexThemeOption) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose a theme") },
        text = {
            Column {
                Text("Changes the app background, dashboard and settings surfaces, shared controls, and the Text and Filter panels. Other editor panels and specialist screens are being migrated. Timeline track colors stay fixed so video and audio layers remain recognizable.", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                ApexThemeOption.entries.forEach { option ->
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable { onSelect(option) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = option == selected, onClick = { onSelect(option) })
                        Row(
                            modifier = Modifier.width(54.dp).height(26.dp).clip(RoundedCornerShape(8.dp))
                                .background(option.palette.bgSurface)
                                .border(1.dp, option.palette.border, RoundedCornerShape(8.dp))
                                .padding(horizontal = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(Modifier.size(10.dp).clip(RoundedCornerShape(50)).background(option.palette.primary))
                            Box(Modifier.size(10.dp).clip(RoundedCornerShape(50)).background(option.palette.secondary))
                            Box(Modifier.size(10.dp).clip(RoundedCornerShape(50)).background(option.palette.bgElevated))
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            option.displayName,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

@Composable
private fun EmailFallbackDialog(
    topic: ContactTopic,
    onDismiss: () -> Unit,
    onCopyAddress: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("No email app available") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("We couldn't open an email composer. You can still contact us about: ${topic.title.lowercase()}.")
                Text(SUPPORT_EMAIL, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                Text("Subject: ${topic.subject}", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = { TextButton(onClick = onCopyAddress) { Text("Copy email") } }
    )
}

@Composable
private fun VideoChoiceRow(
    title: String,
    subtitle: String,
    options: List<String>,
    selected: String,
    testTagPrefix: String,
    enabled: Boolean = true,
    onSelect: (String) -> Unit
) {
    Column {
        Text(
            title,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            subtitle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option ->
                val isSelected = option == selected
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                        )
                        .border(
                            1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                            RoundedCornerShape(50)
                        )
                        .clickable(enabled = enabled) { onSelect(option) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .testTag("$testTagPrefix-$option"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        option,
                        color = when {
                            !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            isSelected -> MaterialTheme.colorScheme.onPrimary
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun PremiumEditorToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Brush.linearGradient(listOf(tint, tint.copy(alpha = 0.5f)))),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Icon(
            Icons.Default.ChevronRight, null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * Social account links for the Admin / Support "Please Support me" section.
 *
 * Only real configured links from [SocialLinks.defaults] are exposed; no
 * placeholder social handles are shipped.
 */
object AdminSupportLinks {
    private val supportedKeys = setOf("facebook", "instagram", "threads", "whatsapp", "youtube")

    /** All verified support/social links shown in the Admin & Support section. */
    fun all(): List<SocialLink> =
        SocialLinks.defaults.filter { it.key in supportedKeys }
}

/** Brand icon fallback when the Compose icon library lacks a brand icon. */
private fun brandIcon(key: String): ImageVector = when (key) {
    "facebook" -> Icons.Default.Link
    "instagram" -> Icons.Default.Camera
    "threads" -> Icons.Default.ChatBubbleOutline
    "whatsapp" -> Icons.Default.Message
    "youtube" -> Icons.Default.PlayCircleOutline
    "telegram" -> Icons.AutoMirrored.Filled.Send
    else -> Icons.Default.Link
}

/** Admin / Support section: "Please Support me" heading + tappable social icons. */
@Composable
private fun AdminSupportSection() {
    val context = LocalContext.current
    val links = AdminSupportLinks.all()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // Admin/support profile image (bundled app asset).
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(id = com.apexstudio.app.R.drawable.admin_support),
            contentDescription = "ApexStudio admin profile",
            modifier = Modifier
                .size(96.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .border(2.dp, MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.CircleShape),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Please Support me",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        Text(
            text = "Follow ApexStudio on social media.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            links.forEach { link ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val ready = link.url.startsWith("https://")
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                            .clickable(
                                onClick = {
                                    if (ready) {
                                        context.startActivity(
                                            android.content.Intent(
                                                android.content.Intent.ACTION_VIEW,
                                                android.net.Uri.parse(link.url)
                                            )
                                        )
                                    }
                                },
                                enabled = ready,
                                role = androidx.compose.ui.semantics.Role.Button
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = brandIcon(link.key),
                            contentDescription = "${link.label} ${link.subtitle}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Text(
                        text = link.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
        Text(
            text = "Icons open your account/page. Some links are placeholders — replace them with real handles before shipping.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}
