package com.apexstudio.app.ui.screens.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.testTag
import com.apexstudio.app.data.template.UserProjectTemplate
import com.apexstudio.app.presentation.viewmodel.applySavedUserTemplate
import com.apexstudio.app.presentation.viewmodel.deleteSavedUserTemplate
import com.apexstudio.app.presentation.viewmodel.listSavedUserTemplates
import com.apexstudio.app.presentation.viewmodel.saveCurrentProjectAsTemplate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.media.TimelineThumbnailCache
import com.apexstudio.app.data.template.AutoTemplateCatalog
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.autoTemplateSourceClips
import com.apexstudio.app.presentation.viewmodel.autoTemplateSummary
import com.apexstudio.app.presentation.viewmodel.previewAutoTemplate
import com.apexstudio.app.presentation.viewmodel.commitAutoTemplate
import com.apexstudio.app.presentation.viewmodel.cancelAutoTemplatePreview
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import java.util.Locale

@Composable
fun AutoTemplatesPanel(state: EditorState, vm: EditorViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val sourceClip = state.project?.let { vm.autoTemplateSourceClips(it, state.selectedClipId).firstOrNull() }
    val thumbClip = remember(state.project?.id) { mutableStateOf<MediaClip?>(null) }
    if (sourceClip != null && (thumbClip.value == null || vm.autoTemplatePreviewTemplateId == null)) {
        thumbClip.value = sourceClip
    }
    val effectiveThumbClip = thumbClip.value

    var selectedTemplateId by remember { mutableStateOf<String?>(vm.autoTemplatePreviewTemplateId) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(ApexPalette.BgSurface)
            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            // Apply/Cancel must sit above the phone's system buttons
            // (Prince, 20 Dec 2026: Apply was covered).
            .navigationBarsPadding()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Auto Templates",
                style = TextStyle(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = ApexPalette.TextPrimary
                ),
                modifier = Modifier.weight(1f)
            )
            Box(
                Modifier
                    .size(28.dp)
                    .clickable { vm.cancelAutoTemplatePreview(); onClose() }
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Close",
                    tint = ApexPalette.TextPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Text(
            text = "Pick a template — your video is cut into its slots with effects, speed and transitions. Beat Cuts uses fixed cuts, no music beat detection.",
            style = TextStyle(fontSize = 11.sp, color = ApexPalette.TextSecondary),
            modifier = Modifier.padding(top = 8.dp)
        )

        if (effectiveThumbClip == null && sourceClip == null) {
            Text(
                text = "Add a video clip to the main timeline first, then pick a template.",
                style = TextStyle(fontSize = 11.sp, color = ApexPalette.TextSecondary),
                modifier = Modifier.padding(top = 24.dp)
            )
        } else {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(AutoTemplateCatalog.templates, key = { _, template -> template.id }) { index, template ->
                    val accent = Color(template.accentArgb.toInt())
                    val selected = selectedTemplateId == template.id
                    val summary = remember(template.id, effectiveThumbClip?.id) {
                        vm.autoTemplateSummary(template.id)
                    }
                    var bitmap by remember(template.id, effectiveThumbClip?.id) {
                        mutableStateOf<Bitmap?>(null)
                    }
                    LaunchedEffect(template.id, effectiveThumbClip?.id) {
                        val clip = effectiveThumbClip ?: return@LaunchedEffect
                        val span = (clip.trimEndMs - clip.trimStartMs).coerceAtLeast(1)
                        val keyMs = span * (index + 1) / (AutoTemplateCatalog.templates.size + 1)
                        bitmap = TimelineThumbnailCache.frameFor(context, clip, keyMs, 160, 213)
                    }

                    Column(
                        modifier = Modifier
                            .width(96.dp)
                            .background(if (selected) accent.copy(alpha = 0.14f) else Color.Transparent)
                            .border(
                                if (selected) 2.dp else 0.dp,
                                if (selected) accent else Color.Transparent,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                if (vm.previewAutoTemplate(template.id)) {
                                    selectedTemplateId = template.id
                                }
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(128.dp)
                                .clip(RoundedCornerShape(12.dp))
                        ) {
                            val bmp = bitmap
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(Modifier.fillMaxSize().background(accent))
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                accent.copy(alpha = 0.55f)
                                            )
                                        )
                                    )
                            )
                            Text(
                                text = template.name,
                                style = TextStyle(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                ),
                                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
                            )
                        }

                        val seconds = if (summary != null) summary.totalOutputMs / 1000.0 else template.cycleOutputMs / 1000.0
                        val summaryText = if (summary != null) {
                            "${summary.clipCount} clips · ${String.format(Locale.getDefault(), "%.1f", seconds)}s"
                        } else {
                            "~${String.format(Locale.getDefault(), "%.1f", seconds)}s"
                        }
                        Text(
                            text = summaryText,
                            style = TextStyle(fontSize = 9.sp, color = ApexPalette.TextSecondary),
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        Text(
                            text = template.description,
                            style = TextStyle(fontSize = 8.5.sp, color = ApexPalette.TextSecondary),
                            maxLines = 2,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }

            if (selectedTemplateId != null) {
                Text(
                    text = "Live preview is playing with speed and effects; transitions are baked into the export. Apply keeps this template, Cancel restores your original edit.",
                    style = TextStyle(fontSize = 11.sp, color = ApexPalette.TextSecondary),
                    modifier = Modifier.padding(top = 16.dp)
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        // User-authored project templates (save current edit & reload as editable project)
        var userTemplates by remember(state.project?.id) {
            mutableStateOf<List<UserProjectTemplate>>(vm.listSavedUserTemplates())
        }
        var showSaveDialog by remember { mutableStateOf(false) }
        var draftTemplateName by remember(state.project?.name) {
            mutableStateOf("${state.project?.name?.ifBlank { "My Project" } ?: "My Project"} Template")
        }
        var templateStatus by remember { mutableStateOf<String?>(null) }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "My Templates (${userTemplates.size})",
                style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ApexPalette.TextPrimary),
            )
            OutlinedButton(
                onClick = { showSaveDialog = !showSaveDialog },
                enabled = state.project != null,
                modifier = Modifier.testTag("template-save-current-button"),
            ) {
                Icon(Icons.Default.BookmarkAdd, contentDescription = "Save project as template", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save as Template", fontSize = 11.sp)
            }
        }
        if (showSaveDialog) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = draftTemplateName,
                    onValueChange = { draftTemplateName = it },
                    label = { Text("Template name", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("template-save-name-input"),
                )
                TextButton(
                    onClick = {
                        val saved = vm.saveCurrentProjectAsTemplate(draftTemplateName)
                        if (saved != null) {
                            userTemplates = vm.listSavedUserTemplates()
                            templateStatus = "Saved “${saved.name}”"
                            showSaveDialog = false
                        } else {
                            templateStatus = "Could not save template"
                        }
                    },
                    modifier = Modifier.testTag("template-save-confirm-button"),
                ) {
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            }
        }
        templateStatus?.let { msg ->
            Text(
                text = msg,
                style = TextStyle(fontSize = 10.sp, color = ApexPalette.NeonCyan),
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (userTemplates.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            ) {
                itemsIndexed(userTemplates, key = { _, t -> t.id }) { _, tpl ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(ApexPalette.BgElevated)
                            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(12.dp))
                            .clickable {
                                if (vm.applySavedUserTemplate(tpl)) {
                                    templateStatus = "Applied “${tpl.name}”"
                                    onClose()
                                }
                            }
                            .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp)
                            .testTag("user-template-${tpl.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.padding(end = 6.dp)) {
                            Text(
                                text = tpl.name,
                                style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = ApexPalette.TextPrimary),
                            )
                            Text(
                                text = "${tpl.clipSlots.size} slots · ${String.format(Locale.US, "%.1fs", tpl.durationMs / 1000f)}",
                                style = TextStyle(fontSize = 10.sp, color = ApexPalette.TextSecondary),
                            )
                        }
                        IconButton(
                            onClick = {
                                if (vm.deleteSavedUserTemplate(tpl.id)) {
                                    userTemplates = vm.listSavedUserTemplates()
                                }
                            },
                            modifier = Modifier.testTag("user-template-delete-${tpl.id}"),
                        ) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = "Delete template ${tpl.name}",
                                tint = ApexPalette.TextSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(12.dp))
                    .clickable {
                        vm.cancelAutoTemplatePreview()
                        onClose()
                    }
            ) {
                Text(
                    text = "Cancel",
                    style = TextStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = ApexPalette.TextPrimary
                    ),
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .background(
                        if (selectedTemplateId != null) ApexPalette.NeonCyan
                        else ApexPalette.NeonCyan.copy(alpha = 0.35f)
                    )
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = selectedTemplateId != null) {
                        if (vm.commitAutoTemplate()) onClose()
                    }
            ) {
                Text(
                    text = "Apply",
                    style = TextStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Black.copy(alpha = if (selectedTemplateId != null) 1f else 0.5f)
                    ),
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
    }
}
