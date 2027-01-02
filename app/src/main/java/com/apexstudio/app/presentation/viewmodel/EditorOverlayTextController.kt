package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.*
import com.apexstudio.app.presentation.state.*
import com.apexstudio.app.data.export.ProjectTextOverlayTimeline
import com.apexstudio.app.data.export.ProjectStickerTimeline
import kotlinx.coroutines.flow.update
import com.apexstudio.app.domain.model.timeline.addAnimationKeyframeAt
import com.apexstudio.app.domain.model.timeline.animationKeyframeTimes
import com.apexstudio.app.domain.model.timeline.moveAnimationKeyframe
import com.apexstudio.app.domain.model.timeline.removeAnimationKeyframeAt


import com.apexstudio.app.domain.model.timeline.sharedStickerItem
import com.apexstudio.app.domain.model.timeline.syncSharedTimeline
import com.apexstudio.app.domain.model.timeline.updateSharedStickerItem
// Phase D: PiP overlay preview. setOverlayTransform persists the
// (x, y, scale, opacity) tuple so a pinch-zoom doesn't get clobbered
// by unrelated state recompositions. setOverlayClip registers /
// clears which clip owns the transform. clearOverlay resets both.
fun EditorViewModel.setOverlayTransform(transform: com.apexstudio.app.presentation.state.OverlayTransform) =
    _state.update { it.copy(overlayTransform = transform) }

fun EditorViewModel.setOverlayClip(clipId: String?) =
    _state.update { it.copy(overlayClipId = clipId) }

fun EditorViewModel.clearOverlay() = _state.update {
    it.copy(overlayClipId = null, overlayTransform = com.apexstudio.app.presentation.state.OverlayTransform.Identity)
}

fun EditorViewModel.setPendingAddAsOverlay(v: Boolean) = _state.update {
    it.copy(pendingAddAsOverlay = v)
}

fun EditorViewModel.setPendingAddAsAudio(v: Boolean) = _state.update {
    it.copy(pendingAddAsAudio = v)
}

/** Route the next media-picker result to overlay layer [layer] (1..9). */
fun EditorViewModel.setPendingAddToLayer(layer: Int?) = _state.update {
    it.copy(pendingAddToLayer = layer?.coerceIn(1, MAX_VIDEO_LAYERS - 1))
}


fun EditorViewModel.openStickerPanel() = _state.update { it.copy(stickerPanelOpen = true) }

fun EditorViewModel.closeStickerPanel() = _state.update { it.copy(stickerPanelOpen = false) }

fun EditorViewModel.addStickerOverlay(symbolOrUri: String, category: String, name: String) {
    if (_state.value.project == null || symbolOrUri.isBlank()) return
    val (startMs, endMs) = defaultOverlayWindow(
        livePlayheadMs(), 0L, _state.value.durationMs.coerceAtLeast(1L)
    )
    pushUndo()
    val newSticker = StickerOverlay(
        symbolOrUri = symbolOrUri,
        category = category,
        name = name,
        x = 0.5f,
        y = 0.5f,
        sizeScale = 1f,
        opacity = 1f,
        startMs = startMs,
        endMs = endMs
    )
    _state.update { st ->
        val proj = st.project ?: return@update st
        val updatedStickers = proj.stickers + newSticker
        st.copy(project = proj.copy(stickers = updatedStickers))
    }
    persistProject(refreshLegacyTextStickerFields = true)
}


fun EditorViewModel.openTextPanel(initialTab: String? = null) = _state.update {
    it.copy(textPanelOpen = true, textPanelStartsOnCaptions = false, textPanelInitialTab = initialTab, textHubOpen = false)
}

/** Opens the real speech-recognition controls without running inference automatically. */
fun EditorViewModel.openCaptionsPanel() = _state.update {
    it.copy(textPanelOpen = true, textPanelStartsOnCaptions = true, textPanelInitialTab = "CAPTIONS", textHubOpen = false)
}

/** Tap-to-edit (Prince, 14 Dec 2026): text/banner layer tap = select + edit panel khule. */
fun EditorViewModel.openTextOverlayEditor(id: String) {
    selectTextOverlay(id)
    openTextPanel("EDIT")
}

/**
 * Timeline vertical drag reorder (Prince, 14 Dec 2026): banner/text
 * layer upar drag = bring forward (+1), neeche = send backward (-1).
 * Stacking order is the owner clip's textOverlays list order, same
 * order preview/export render in.
 */
private val lastTextReorderUndoMs = mutableMapOf<String, Long>()
private val pendingReorderOriginalIds = mutableMapOf<String, List<String>>()

fun EditorViewModel.reorderTextOverlay(clipId: String, overlayId: String, direction: Int) {
    // Direction 0 = drag-end commit: sirf asal reorder par save.
    if (direction == 0) {
        lastTextReorderUndoMs.remove(clipId)
        if (pendingReorderOriginalIds.remove(clipId) != null) {
            persistProject(refreshLegacyTextStickerFields = true)
        }
        return
    }
    // Direction 2 = drag cancel: purani order wapas, undo snapshot
    // nahi, disk par purani order hi hai is liye save bhi nahi.
    if (direction == 2) {
        val originalIds = pendingReorderOriginalIds.remove(clipId)
        if (originalIds != null) {
            _state.update { state ->
                val current = state.project ?: return@update state
                state.copy(
                    project = current.copy(
                        clips = current.clips.map { c ->
                            if (c.id != clipId) c else {
                                val byId = c.textOverlays.associateBy { it.id }
                                c.copy(
                                    textOverlays = originalIds.mapNotNull { byId[it] } +
                                        c.textOverlays.filter { it.id !in originalIds }
                                )
                            }
                        }
                    )
                )
            }
        }
        lastTextReorderUndoMs.remove(clipId)
        return
    }
    val project = _state.value.project ?: return
    // Abandoned drag / deleted clip entries saaf karo (bounded map).
    val liveClipIds = project.clips.mapTo(mutableSetOf()) { it.id }
    pendingReorderOriginalIds.keys.retainAll(liveClipIds)
    lastTextReorderUndoMs.keys.retainAll(liveClipIds)
    val clip = project.clips.firstOrNull { it.id == clipId } ?: return
    val index = clip.textOverlays.indexOfFirst { it.id == overlayId }
    val target = index + direction
    if (index < 0 || target !in clip.textOverlays.indices) return
    if (clipId !in pendingReorderOriginalIds) {
        pendingReorderOriginalIds[clipId] = clip.textOverlays.map { it.id }
    }
    // Ek drag = ek undo entry (Kilo #490).
    val nowMs = System.currentTimeMillis()
    if (nowMs - (lastTextReorderUndoMs[clipId] ?: 0L) > 1_000L) pushUndo()
    lastTextReorderUndoMs[clipId] = nowMs
    _state.update { state ->
        val current = state.project ?: return@update state
        state.copy(
            project = current.copy(
                clips = current.clips.map { c ->
                    if (c.id != clipId) c else {
                        val layers = c.textOverlays.toMutableList()
                        val moved = layers.removeAt(index)
                        layers.add(target, moved)
                        c.copy(textOverlays = layers)
                    }
                }
            )
        )
    }
}

fun EditorViewModel.closeTextPanel() = _state.update {
    // Leaving the panel ends any un-applied animation preview; the
    // saved animation was never touched by previewing.
    it.copy(
        textPanelOpen = false, textPanelStartsOnCaptions = false,
        textPanelInitialTab = null, textAnimPreview = null
    )
}

/** Consolidated Text sheet behind the bottom toolbar's Text entry. */
fun EditorViewModel.openTextHub() = _state.update { it.copy(textHubOpen = true) }

fun EditorViewModel.closeTextHub() = _state.update { it.copy(textHubOpen = false) }

/** Apply a speech/thought bubble template to a text item (words/timing stay). */
fun EditorViewModel.applyTextBubble(
    clipId: String,
    overlayId: String,
    template: com.apexstudio.app.data.text.TextBubble.BubbleTemplate
) = updateTextOverlay(clipId, overlayId) {
    it.copy(
        bubbleShape = template.shape.id,
        bubbleColorArgb = template.theme.fillArgb,
        bubbleOutlineArgb = template.theme.outlineArgb,
        colorArgb = template.theme.textArgb,
        // The bubble replaces the background pill; keep one backdrop.
        bgArgb = null,
        gradientStartArgb = null,
        gradientEndArgb = null
    )
}

fun EditorViewModel.setTextBubbleTail(clipId: String, overlayId: String, tailId: String) =
    updateTextOverlay(clipId, overlayId) {
        it.copy(bubbleTail = com.apexstudio.app.data.text.TextBubble.Tail.fromId(tailId).id)
    }

fun EditorViewModel.clearTextBubble(clipId: String, overlayId: String) =
    updateTextOverlay(clipId, overlayId) {
        it.copy(bubbleShape = null, bubbleColorArgb = null, bubbleOutlineArgb = null)
    }

fun EditorViewModel.setTextOverlayWave(
    clipId: String, overlayId: String,
    amplitudePx: Float, frequency: Float, phase: Float, speed: Float,
    enabled: Boolean
) = updateTextOverlay(clipId, overlayId) {
    it.copy(
        waveEnabled = enabled, waveAmplitudePx = amplitudePx,
        waveFrequency = frequency, wavePhase = phase, waveSpeed = speed
    )
}

/** Re-apply a saved text look (style + animation + bubble) to a text item. */
fun EditorViewModel.applySavedTextPreset(
    clipId: String,
    overlayId: String,
    preset: com.apexstudio.app.data.text.SavedTextPreset
) = updateTextOverlay(clipId, overlayId) { preset.applyTo(it) }

fun EditorViewModel.selectTextOverlay(id: String?) = _state.update {
    // Universal tap-to-edit: picking a text/banner/bubble item clears
    // every other item kind (sticker, audio, adjustment + inspector,
    // transition, marker, PiP canvas box). The owner clip selection
    // is kept so the clip stays highlighted on the timeline.
    if (id == null) {
        it.copy(
            selectedTextOverlayId = null,
            textAnimPreview = it.textAnimPreview?.takeIf { p -> p.overlayId == id }
        )
    } else {
        // Resolve the OWNER clip from the overlay id (canvas taps do
        // not pass it): preserving the previous selectedClipId could
        // highlight a different clip than the one owning this text.
        val ownerClipId = it.project?.clips?.firstOrNull { clip ->
            clip.textOverlays.any { overlay -> overlay.id == id }
        }?.id ?: it.selectedClipId
        it.clearedItemSelection().copy(
            selectedClipId = ownerClipId,
            selectedTextOverlayId = id,
            // A preview belongs to one overlay; selecting another text
            // ends it instead of looping a candidate on stale target.
            textAnimPreview = it.textAnimPreview?.takeIf { p -> p.overlayId == id }
        )
    }
}


private data class TextOverlayOwner(val clip: MediaClip, val overlay: TextOverlay)

/** Pick a clear default anchor so adding/duplicating a title does not stack it on existing text. */
private fun suggestedTextOverlayAnchor(
    existing: List<TextOverlay>,
    requestedX: Float,
    requestedY: Float,
): Pair<Float, Float> {
    val x = requestedX.coerceIn(0.08f, 0.92f)
    val y = requestedY.coerceIn(0.08f, 0.92f)
    val candidates = listOf(
        x to y,
        x to (y + 0.32f), x to (y - 0.32f),
        (x + 0.32f) to y, (x - 0.32f) to y,
        (x + 0.24f) to (y + 0.24f), (x - 0.24f) to (y + 0.24f),
        (x + 0.24f) to (y - 0.24f), (x - 0.24f) to (y - 0.24f),
        0.2f to 0.2f, 0.5f to 0.2f, 0.8f to 0.2f,
        0.2f to 0.5f, 0.8f to 0.5f, 0.2f to 0.8f, 0.5f to 0.8f, 0.8f to 0.8f,
    ).map { (candidateX, candidateY) ->
        candidateX.coerceIn(0.08f, 0.92f) to candidateY.coerceIn(0.08f, 0.92f)
    }.distinct()

    fun nearestDistanceSquared(candidate: Pair<Float, Float>): Float =
        existing.minOfOrNull { overlay ->
            val dx = candidate.first - overlay.x
            val dy = candidate.second - overlay.y
            dx * dx + dy * dy
        } ?: Float.POSITIVE_INFINITY

    val minimumSpacingSquared = 0.30f * 0.30f
    return candidates.firstOrNull { nearestDistanceSquared(it) >= minimumSpacingSquared }
        ?: candidates.maxByOrNull(::nearestDistanceSquared)
        ?: (x to y)
}

/** Resolve owner by explicit clip first; only non-null group IDs link across clips. */
private fun resolveTextOverlayOwner(clips: List<MediaClip>, clipId: String?, overlayId: String): TextOverlayOwner? {
    if (overlayId.isBlank()) return null
    val requested = clipId?.let { id -> clips.firstOrNull { it.id == id && it.textOverlays.any { ov -> ov.id == overlayId } } }
    requested?.let { owner -> return TextOverlayOwner(owner, owner.textOverlays.first { it.id == overlayId }) }
    clips.asSequence().flatMap { clip -> clip.textOverlays.asSequence().map { clip to it } }
        .firstOrNull { (_, overlay) -> overlay.id == overlayId && overlay.projectTextLayerId != null }
        ?.let { (clip, overlay) -> return TextOverlayOwner(clip, overlay) }
    clips.forEach { clip -> clip.textOverlays.firstOrNull { it.id == overlayId }?.let { return TextOverlayOwner(clip, it) } }
    return null
}

/** Default on-screen time for a newly added text/sticker (Prince,
 *  11 Dec: new text must NOT span the whole video by default). */
internal const val NEW_OVERLAY_DEFAULT_DURATION_MS = 4_000L

/** Window of [durationMs] starting at [playheadMs], clamped inside
 *  [rangeStartMs]..[rangeEndMs]; near the end the start shifts back
 *  so the full duration fits when the range allows it. */
internal fun defaultOverlayWindow(
    playheadMs: Long, rangeStartMs: Long, rangeEndMs: Long,
    durationMs: Long = NEW_OVERLAY_DEFAULT_DURATION_MS
): Pair<Long, Long> {
    val end = rangeEndMs.coerceAtLeast(rangeStartMs + 1L)
    var start = playheadMs.coerceIn(rangeStartMs, end - 1L)
    if (start + durationMs > end) start = (end - durationMs).coerceAtLeast(rangeStartMs)
    return start to minOf(start + durationMs, end)
}

fun EditorViewModel.addTextOverlay(clipId: String, text: String = "", x: Float = 0.5f, y: Float = 0.35f) {
    val owner = _state.value.project?.clips?.firstOrNull { it.id == clipId } ?: return
    val (placedX, placedY) = suggestedTextOverlayAnchor(owner.textOverlays, x, y)
    // Short window at the playhead, never the whole video; the user
    // extends it with the timeline edge handles or Duration choices.
    val clipStart = owner.timelineOffsetMs.coerceAtLeast(0L)
    val (startMs, endMs) = defaultOverlayWindow(
        livePlayheadMs(), clipStart,
        clipStart + owner.effectiveDurationMs().coerceAtLeast(1L)
    )
    pushUndo()
    val overlay = com.apexstudio.app.domain.model.TextOverlay.of(
        text = text, x = placedX, y = placedY, startMs = startMs, endMs = endMs
    ).copy(
        // Text & Overlay Fix Pack v1.2: persist karaoke word timings
        // with the overlay so save/load keeps them.
        captionWords = com.apexstudio.app.data.text.TextAnimationEngine
            .splitIntoWords(text, startMs, (endMs - startMs).coerceAtLeast(0L))
    )
    updateClip(clipId) { it.copy(textOverlays = it.textOverlays + overlay) }
    _state.update { it.copy(selectedTextOverlayId = overlay.id) }
}


/** Plain duration choices for the selected text/banner/bubble:
 *  [durationMs] null = full owner clip (explicit user choice only);
 *  otherwise the window keeps its start and lasts that long,
 *  shifting back inside the clip when needed. */
fun EditorViewModel.setSelectedTextOverlayDuration(durationMs: Long?) {
    val state = _state.value
    val overlayId = state.selectedTextOverlayId ?: return
    val owners = state.project?.clips?.filter { c ->
        c.textOverlays.any { it.id == overlayId }
    }.orEmpty()
    val owner = owners.firstOrNull() ?: return
    // Project text layers span several clips: the window range is
    // the union of every owner clip, not just the first (Kilo #434).
    val clipStart = owners.minOf { it.timelineOffsetMs.coerceAtLeast(0L) }
    val clipEnd = owners.maxOf {
        it.timelineOffsetMs.coerceAtLeast(0L) + it.effectiveDurationMs().coerceAtLeast(1L)
    }
    val current = textOverlayProjectRange(overlayId)
    val start = (current?.startMs ?: clipStart).coerceIn(clipStart, (clipEnd - 1L).coerceAtLeast(clipStart))
    // Duration button now shares the SAME trim code path as the
    // timeline edge handles (updateTextOverlayProjectRange), so the
    // two controls can never diverge in state/value.
    val newStart: Long
    val newEnd: Long
    if (durationMs == null) {
        newStart = clipStart
        newEnd = clipEnd
    } else {
        newStart = start
        newEnd = (start + durationMs).coerceIn(start + 1L, clipEnd)
    }
    updateTextOverlayProjectRange(overlayId, newStart, newEnd, ownerClipId = owner.id)
}

/** Same plain duration choices for the selected sticker. */
fun EditorViewModel.setSelectedStickerDuration(durationMs: Long?) {
    val state = _state.value
    val stickerId = state.selectedStickerId ?: return
    val project = state.project ?: return
    val owners = project.clips.filter { c -> c.stickers.any { it.id == stickerId } }
    val isProjectSticker = project.stickers.any { it.id == stickerId }
    if (owners.isEmpty() && !isProjectSticker) return
    val rangeStart = if (owners.isEmpty()) 0L
        else owners.minOf { it.timelineOffsetMs.coerceAtLeast(0L) }
    val rangeEnd = if (owners.isEmpty()) state.durationMs.coerceAtLeast(1L)
        else owners.maxOf {
            it.timelineOffsetMs.coerceAtLeast(0L) + it.effectiveDurationMs().coerceAtLeast(1L)
        }
    pushUndo()
    _state.update { st ->
        val p = st.project ?: return@update st
        fun window(startMs: Long): Pair<Long, Long> =
            if (durationMs == null) rangeStart to rangeEnd
            else defaultOverlayWindow(startMs, rangeStart, rangeEnd, durationMs)
        st.copy(project = p.copy(
            stickers = p.stickers.map {
                if (it.id == stickerId) window(it.startMs).let { (s, e) -> it.copy(startMs = s, endMs = e) } else it
            },
            clips = p.clips.map { clip ->
                clip.copy(stickers = clip.stickers.map {
                    if (it.id == stickerId) window(it.startMs).let { (s, e) -> it.copy(startMs = s, endMs = e) } else it
                })
            }
        ))
    }
    persistProject(refreshLegacyTextStickerFields = true)
}

fun EditorViewModel.setTextOverlayAnimation(clipId: String, overlayId: String, animationType: String, durationMs: Long = 800L) =
    updateTextOverlay(clipId, overlayId) { it.copy(animationType = animationType, animationDurationMs = durationMs) }


fun EditorViewModel.updateTextOverlay(
    clipId: String,
    overlayId: String,
    persist: Boolean = true,
    transform: (com.apexstudio.app.domain.model.TextOverlay) -> com.apexstudio.app.domain.model.TextOverlay
) {
    var found = false
    _state.update { state ->
        val project = state.project ?: return@update state
        val target = resolveTextOverlayOwner(project.clips, clipId, overlayId) ?: return@update state
        val groupId = target.overlay.projectTextLayerId
        val updatedClips = project.clips.map { clip ->
            if (groupId != null) {
                clip.copy(textOverlays = clip.textOverlays.map { overlay ->
                    if (overlay.projectTextLayerId == groupId) {
                        found = true
                        transform(overlay)
                    } else overlay
                })
            } else if (clip.id == target.clip.id) {
                clip.copy(textOverlays = clip.textOverlays.map { overlay ->
                    if (overlay.id == overlayId) { found = true; transform(overlay) } else overlay
                })
            } else clip
        }
        if (found) state.copy(
            project = project.copy(clips = updatedClips).syncSharedTimeline(refreshLegacyAnimation = true)
        ) else state
    }
    if (persist && found) persistProject()
}

fun EditorViewModel.moveTextOverlay(
    clipId: String,
    overlayId: String,
    dx: Float,
    dy: Float,
    persist: Boolean = true
) {
    updateTextOverlay(clipId, overlayId, persist = persist) {
        // Size-aware clamp: keep the text centre far enough from the
        // frame edges that even long titles (auto-fit to ~90% of frame
        // width at sizeScale 1) cannot overflow. Previous 0.04/0.96
        // margin let wide text spill past the frame.
        it.copy(
            x = (it.x + dx).coerceIn(0.12f, 0.88f),
            y = (it.y + dy).coerceIn(0.12f, 0.88f)
        )
    }
}


/** Editing a generated karaoke slice edits its phrase siblings; stale word offsets remain guarded by their source fingerprint. */
fun EditorViewModel.setTextOverlayText(clipId: String, overlayId: String, text: String) {
    val initialProject = _state.value.project ?: return
    val initialOwner = resolveTextOverlayOwner(initialProject.clips, clipId, overlayId) ?: return
    val groupId = initialOwner.overlay.karaokePhraseGroupId?.takeIf { it.isNotBlank() }
    if (groupId == null) {
        updateTextOverlay(clipId, overlayId) { ov ->
            ov.copy(
                text = text,
                captionWords = if (ov.endMs == Long.MAX_VALUE) emptyList()
                else com.apexstudio.app.data.text.TextAnimationEngine.splitIntoWords(
                    text, ov.startMs, (ov.endMs - ov.startMs).coerceAtLeast(0L)
                )
            )
        }
        return
    }

    var found = false
    _state.update { state ->
        found = false
        val project = state.project ?: return@update state
        val owner = resolveTextOverlayOwner(project.clips, clipId, overlayId) ?: return@update state
        if (owner.overlay.karaokePhraseGroupId != groupId) return@update state
        if (owner.clip.textOverlays.filter { it.karaokePhraseGroupId == groupId }.all { it.text == text }) {
            return@update state
        }
        val updatedClips = project.clips.map { clip ->
            if (clip.id != owner.clip.id) clip else clip.copy(textOverlays = clip.textOverlays.map { overlay ->
                if (overlay.karaokePhraseGroupId == groupId && overlay.text != text) {
                    found = true
                    overlay.copy(text = text)
                } else overlay
            })
        }
        if (found) state.copy(
            project = project.copy(clips = updatedClips).syncSharedTimeline(refreshLegacyAnimation = true)
        ) else state
    }
    if (found) persistProject()
}

/**
 * Atomically commits typed text for a specific overlay by stable [clipId] and [overlayId]
 * with a single undo step. Allows empty strings (UI displays [TEXT_OVERLAY_PLACEHOLDER]
 * separately without ever storing or exporting it). Returns true if text changed.
 */
fun EditorViewModel.commitTextOverlayText(clipId: String, overlayId: String, text: String): Boolean {
    val initialProject = _state.value.project ?: return false
    val initialOwner = resolveTextOverlayOwner(initialProject.clips, clipId, overlayId) ?: return false
    val groupId = initialOwner.overlay.karaokePhraseGroupId?.takeIf { it.isNotBlank() }
    val linkGroupId = initialOwner.overlay.projectTextLayerId
    val alreadyEqual = if (groupId != null) {
        initialOwner.clip.textOverlays.filter { it.karaokePhraseGroupId == groupId }.all { it.text == text }
    } else if (linkGroupId != null) {
        initialProject.clips.flatMap { it.textOverlays }.filter { it.projectTextLayerId == linkGroupId }.all { it.text == text }
    } else {
        initialOwner.overlay.text == text
    }
    if (alreadyEqual) return false

    pushUndo()
    var changed = false
    _state.update { state ->
        changed = false
        val project = state.project ?: return@update state
        val target = resolveTextOverlayOwner(project.clips, clipId, overlayId) ?: return@update state
        val updatedClips = project.clips.map { clip ->
            clip.copy(textOverlays = clip.textOverlays.map { ov ->
                val match = when {
                    groupId != null -> clip.id == target.clip.id && ov.karaokePhraseGroupId == groupId
                    linkGroupId != null -> ov.projectTextLayerId == linkGroupId
                    else -> clip.id == target.clip.id && ov.id == overlayId
                }
                if (match && ov.text != text) {
                    changed = true
                    ov.copy(
                        text = text,
                        captionWords = if (ov.endMs == Long.MAX_VALUE || text.isBlank()) emptyList()
                        else com.apexstudio.app.data.text.TextAnimationEngine.splitIntoWords(
                            text, ov.startMs, (ov.endMs - ov.startMs).coerceAtLeast(0L)
                        )
                    )
                } else ov
            })
        }
        if (changed) state.copy(
            project = project.copy(clips = updatedClips).syncSharedTimeline(refreshLegacyAnimation = true)
        ) else state
    }
    if (changed) persistProject(refreshLegacyTextStickerFields = true)
    return changed
}

fun EditorViewModel.addOrUpdateTextClipKeyframe(
    clipId: String,
    overlayId: String,
    clipLocalTimeMs: Long,
    transform: (com.apexstudio.app.domain.model.TextKeyframe) -> com.apexstudio.app.domain.model.TextKeyframe = { it }
) {
    pushUndo()
    updateTextOverlay(clipId, overlayId, persist = true) { ov ->
        com.apexstudio.app.domain.model.TextKeyframeEvaluator.addOrUpdate(ov, clipLocalTimeMs, transform = transform)
    }
}

fun EditorViewModel.moveTextClipKeyframe(
    clipId: String,
    overlayId: String,
    keyframeId: String,
    newTimeMs: Long
) {
    pushUndo()
    updateTextOverlay(clipId, overlayId, persist = true) { ov ->
        com.apexstudio.app.domain.model.TextKeyframeEvaluator.move(ov, keyframeId, newTimeMs)
    }
}

fun EditorViewModel.deleteTextClipKeyframe(
    clipId: String,
    overlayId: String,
    keyframeId: String
) {
    pushUndo()
    updateTextOverlay(clipId, overlayId, persist = true) { ov ->
        com.apexstudio.app.domain.model.TextKeyframeEvaluator.delete(ov, keyframeId)
    }
}

fun EditorViewModel.setTextAutoKeyframe(
    clipId: String,
    overlayId: String,
    enabled: Boolean
) {
    updateTextOverlay(clipId, overlayId, persist = true) { ov ->
        ov.copy(autoKeyframeEnabled = enabled)
    }
}

fun EditorViewModel.updateTextPropertyWithAutoKeyframe(
    clipId: String,
    overlayId: String,
    clipLocalTimeMs: Long,
    forceKeyframe: Boolean = false,
    editOverlay: (com.apexstudio.app.domain.model.TextOverlay) -> com.apexstudio.app.domain.model.TextOverlay
) {
    pushUndo()
    updateTextOverlay(clipId, overlayId, persist = true) { ov ->
        com.apexstudio.app.domain.model.TextKeyframeEvaluator.applyWithAutoKeyframe(
            ov, clipLocalTimeMs, forceKeyframe, editOverlay
        )
    }
}


fun EditorViewModel.setTextOverlayColor(clipId: String, overlayId: String, colorArgb: Long) =
    updateTextOverlay(clipId, overlayId) { it.copy(colorArgb = colorArgb) }


fun EditorViewModel.setTextOverlayBg(clipId: String, overlayId: String, bgArgb: Long?) =
    updateTextOverlay(clipId, overlayId) { it.copy(bgArgb = bgArgb) }


fun EditorViewModel.setTextOverlaySize(clipId: String, overlayId: String, sizeScale: Float) =
    updateTextOverlay(clipId, overlayId) { it.copy(sizeScale = sizeScale.coerceIn(0.4f, 4f)) }


fun EditorViewModel.setTextOverlayFont(clipId: String, overlayId: String, fontFamily: String) =
    updateTextOverlay(clipId, overlayId) { it.copy(fontFamily = fontFamily) }


fun EditorViewModel.setTextOverlayStyle(clipId: String, overlayId: String, isBold: Boolean, isItalic: Boolean) =
    updateTextOverlay(clipId, overlayId) { it.copy(isBold = isBold, isItalic = isItalic) }


fun EditorViewModel.setTextOverlayStroke(clipId: String, overlayId: String, strokeArgb: Long?) =
    updateTextOverlay(clipId, overlayId) { it.copy(strokeColorArgb = strokeArgb) }


fun EditorViewModel.setTextOverlayShadow(clipId: String, overlayId: String, shadowArgb: Long?) =
    updateTextOverlay(clipId, overlayId) { it.copy(shadowColorArgb = shadowArgb) }


fun EditorViewModel.setTextOverlayAnimDuration(clipId: String, overlayId: String, durationMs: Long) =
    updateTextOverlay(clipId, overlayId) { it.copy(animationDurationMs = durationMs) }


fun EditorViewModel.setTextOverlayOutro(clipId: String, overlayId: String, outroType: String) =
    updateTextOverlay(clipId, overlayId) { it.copy(outroAnimationType = outroType) }


fun EditorViewModel.setTextOverlayOutroDuration(clipId: String, overlayId: String, durationMs: Long) =
    updateTextOverlay(clipId, overlayId) { it.copy(outroAnimationDurationMs = durationMs) }


fun EditorViewModel.setTextOverlayAlign(clipId: String, overlayId: String, align: String) =
    updateTextOverlay(clipId, overlayId) { it.copy(textAlign = align) }


fun EditorViewModel.setTextOverlayLetterSpacing(clipId: String, overlayId: String, spacingEm: Float) =
    updateTextOverlay(clipId, overlayId) { it.copy(letterSpacingEm = spacingEm.coerceIn(-0.1f, 0.5f)) }


fun EditorViewModel.setTextOverlayLineHeight(clipId: String, overlayId: String, scale: Float) =
    updateTextOverlay(clipId, overlayId) { it.copy(lineHeightScale = scale.coerceIn(0.7f, 2f)) }

fun EditorViewModel.setTextOverlayCurve(clipId: String, overlayId: String, amount: Float) =
    updateTextOverlay(clipId, overlayId) { it.copy(curveAmount = amount.coerceIn(-1f, 1f)) }

fun EditorViewModel.setTextOverlayCase(clipId: String, overlayId: String, textCase: String) =
    updateTextOverlay(clipId, overlayId) {
        it.copy(textCase = textCase.uppercase(java.util.Locale.ROOT))
    }


fun EditorViewModel.setTextOverlayGradient(clipId: String, overlayId: String, gradient: Pair<Long, Long>?) =
    updateTextOverlay(clipId, overlayId) {
        it.copy(gradientStartArgb = gradient?.first, gradientEndArgb = gradient?.second)
    }


fun EditorViewModel.duplicateTextOverlay(clipId: String, overlayId: String) {
    val project = _state.value.project ?: return
    val target = resolveTextOverlayOwner(project.clips, clipId, overlayId) ?: return
    val source = target.overlay
    val (placedX, placedY) = suggestedTextOverlayAnchor(
        target.clip.textOverlays,
        source.x + 0.28f,
        source.y + 0.28f,
    )
    val newId = "txt_${java.util.UUID.randomUUID()}"
    val newGroupId = source.projectTextLayerId?.let { java.util.UUID.randomUUID().toString() }
    pushUndo()
    _state.update { state ->
        val current = state.project ?: return@update state
        state.copy(project = current.copy(clips = current.clips.map { owner ->
            val copies = owner.textOverlays.filter { overlay ->
                if (source.projectTextLayerId != null) overlay.projectTextLayerId == source.projectTextLayerId
                else owner.id == target.clip.id && overlay.id == overlayId
            }.map { overlay ->
                overlay.copy(id = newId, projectTextLayerId = newGroupId,
                    karaokePhraseGroupId = null,
                    highlightStartUtf16 = null,
                    highlightEndUtf16 = null,
                    highlightSourceFingerprint = null,
                    x = placedX, y = placedY)
            }
            owner.copy(textOverlays = owner.textOverlays + copies)
        }), selectedTextOverlayId = newId)
    }
    persistProject(refreshLegacyTextStickerFields = true)
}

fun EditorViewModel.applyTextPreset(clipId: String, overlayId: String, preset: com.apexstudio.app.data.text.TextPreset) =
    updateTextOverlay(clipId, overlayId) { preset.applyTo(it) }


fun EditorViewModel.applyTextStyleGallery(clipId: String, overlayId: String, preset: com.apexstudio.app.data.text.TextStylePreset) =
    updateTextOverlay(clipId, overlayId) { preset.applyTo(it) }


/**
 * Applies one canonical Mega Text Studio look (816 renderer-backed presets)
 * to the selected text overlay. The preset is re-resolved from the studio's
 * own catalogue by id, so a stale/foreign preset object can never apply
 * fabricated values; the user's words, timing, transform and keyframes are
 * untouched (see [com.apexstudio.app.data.text.MegaTextPreset.applyTo]).
 */
fun EditorViewModel.applyMegaTextPreset(
    clipId: String,
    overlayId: String,
    preset: com.apexstudio.app.data.text.MegaTextPreset
) = updateTextOverlay(clipId, overlayId) { overlay ->
    val canonical = com.apexstudio.app.data.text.ApexMegaTextStudio.find(preset.id)
    if (canonical != null && canonical == preset) canonical.applyTo(overlay) else overlay
}


fun EditorViewModel.setTextOverlayStrokeWidth(clipId: String, overlayId: String, scale: Float) =
    updateTextOverlay(clipId, overlayId) { it.copy(strokeWidthScale = scale.coerceIn(0f, 3f)) }


fun EditorViewModel.setTextOverlayShadowAngle(clipId: String, overlayId: String, angleDeg: Float) =
    updateTextOverlay(clipId, overlayId) { it.copy(shadowAngleDeg = angleDeg.coerceIn(0f, 360f)) }


fun EditorViewModel.setTextOverlayShadowDistance(clipId: String, overlayId: String, scale: Float) =
    updateTextOverlay(clipId, overlayId) { it.copy(shadowDistanceScale = scale.coerceIn(0f, 3f)) }


fun EditorViewModel.setTextOverlayShadowBlur(clipId: String, overlayId: String, scale: Float) =
    updateTextOverlay(clipId, overlayId) { it.copy(shadowBlurScale = scale.coerceIn(0f, 3f)) }


fun EditorViewModel.setTextOverlayShadowOpacity(clipId: String, overlayId: String, opacity: Float) =
    updateTextOverlay(clipId, overlayId) { it.copy(shadowOpacity = opacity.coerceIn(0f, 1f)) }


fun EditorViewModel.setTextOverlayGlow(clipId: String, overlayId: String, glowArgb: Long?) =
    updateTextOverlay(clipId, overlayId) { it.copy(glowColorArgb = glowArgb) }


fun EditorViewModel.setTextOverlayGlowBlur(clipId: String, overlayId: String, scale: Float) =
    updateTextOverlay(clipId, overlayId) { it.copy(glowBlurScale = scale.coerceIn(0f, 3f)) }


fun EditorViewModel.setTextOverlayBgPadding(clipId: String, overlayId: String, scale: Float) =
    updateTextOverlay(clipId, overlayId) { it.copy(bgPaddingScale = scale.coerceIn(0.25f, 2.5f)) }


fun EditorViewModel.setTextOverlayBgCornerRadius(clipId: String, overlayId: String, scale: Float) =
    updateTextOverlay(clipId, overlayId) { it.copy(bgCornerRadiusScale = scale.coerceIn(0f, 3f)) }


fun EditorViewModel.setTextOverlayBgOpacity(clipId: String, overlayId: String, opacity: Float) =
    updateTextOverlay(clipId, overlayId) { it.copy(bgOpacity = opacity.coerceIn(0f, 1f)) }


/** Apply one curated text look + supported motion as a single undoable edit. */
fun EditorViewModel.applyTextDesignMotion(
    clipId: String,
    overlayId: String,
    preset: com.apexstudio.app.data.text.TextDesignMotionPreset
) = synchronized(this) {
    val state = _state.value
    if (state.selectedClipId != clipId || (state.selectedTextOverlayId != null && state.selectedTextOverlayId != overlayId)) return@synchronized
    val clip = state.project?.clips?.firstOrNull { it.id == clipId } ?: return@synchronized
    val target = clip.textOverlays.firstOrNull { it.id == overlayId } ?: return@synchronized
    val canonical = com.apexstudio.app.data.text.TextDesignMotionPack.presets.firstOrNull { it.id == preset.id }
        ?.takeIf { it == preset } ?: return@synchronized
    if (canonical.applyTo(target) != target) {
        pushUndo()
        updateTextOverlay(clipId, overlayId) { canonical.applyTo(it) }
    }
    // Replay the motion on the canvas immediately. The intro is
    // timed at the overlay's start, so applying while the playhead
    // sits past it showed a static title and looked like the
    // animation never applied. The preview loop uses the same
    // engine math as export; closing the panel/selection clears it.
    // (Also runs when re-tapping the already-applied sample, so the
    // user can always see the motion again.)
    previewTextAnimation(
        clipId,
        overlayId,
        com.apexstudio.app.data.text.TextAnimationAssist.Candidate(
            introType = canonical.animationType,
            outroType = target.outroAnimationType,
            introDurationMs = canonical.animationDurationMs,
            outroDurationMs = target.outroAnimationDurationMs,
            staggerMode = target.staggerMode,
            staggerAmount = target.staggerAmount
        )
    )
}

fun EditorViewModel.removeTextOverlay(clipId: String, overlayId: String) {
    val project = _state.value.project ?: return
    val target = resolveTextOverlayOwner(project.clips, clipId, overlayId) ?: return
    val groupId = target.overlay.projectTextLayerId
    pushUndo()
    _state.update { state ->
        val current = state.project ?: return@update state
        state.copy(project = current.copy(clips = current.clips.map { owner ->
            owner.copy(textOverlays = owner.textOverlays.filterNot { overlay ->
                if (groupId != null) overlay.projectTextLayerId == groupId
                else owner.id == target.clip.id && overlay.id == overlayId
            })
        }), selectedTextOverlayId = state.selectedTextOverlayId.takeUnless { it == overlayId },
            // Deleting the previewed overlay ends its preview too.
            textAnimPreview = state.textAnimPreview?.takeUnless { it.overlayId == overlayId })
    }
    persistProject(refreshLegacyTextStickerFields = true)
}

fun EditorViewModel.selectSticker(id: String?) {
    // Single selection: picking a sticker clears a stale text selection
    // (otherwise the TEXT bar, higher precedence, would keep showing
    // instead of the STICKER bar). The clip selection is kept so the
    // owner clip stays highlighted.
    _state.update {
        // Universal tap-to-edit: same single-selection contract as
        // selectTextOverlay — every other item kind clears, the owner
        // clip stays highlighted.
        if (id == null) {
            it.copy(selectedStickerId = null, stickerCropTargetId = null)
        } else {
            // Clip-attached stickers resolve their owner clip;
            // project-level stickers keep the current clip highlight.
            val ownerClipId = it.project?.clips?.firstOrNull { clip ->
                clip.stickers.any { sticker -> sticker.id == id }
            }?.id ?: it.selectedClipId
            it.clearedItemSelection().copy(
                selectedClipId = ownerClipId,
                selectedStickerId = id
            )
        }
    }
}


fun EditorViewModel.updateTextOverlayTiming(clipId: String, textId: String, startMs: Long, endMs: Long) {
    val project = _state.value.project ?: return
    val entry = com.apexstudio.app.data.export.ProjectCompositionTimeline.build(project.clips)
        .entries.firstOrNull { it.clip.id == clipId } ?: return
    updateTextOverlayProjectRange(textId, entry.timelineStartMs + startMs, entry.timelineStartMs + endMs, ownerClipId = clipId)
}


/** Project-clock range shown by the text duration controls. */
data class TextOverlayProjectRange(val startMs: Long, val endMs: Long) {
    val durationMs: Long get() = endMs - startMs
}

/** Resolve the selected text's real owner, independently of the selected clip. */
fun EditorViewModel.textOverlayOwnerClipId(overlayId: String): String? {
    val project = _state.value.project ?: return null
    val target = resolveTextOverlayOwner(project.clips, _state.value.selectedClipId, overlayId) ?: return null
    return target.clip.id
}

/**
 * Resolve the V1 owner used by the project-clock range. Non-V1 overlays with a
 * colliding ID must not steal the range controls from the V1 text layer.
 */
fun EditorViewModel.textOverlayProjectOwnerClipId(overlayId: String): String? {
    val state = _state.value
    val project = state.project ?: return null
    val timeline = com.apexstudio.app.data.export.ProjectCompositionTimeline.build(project.clips)
    val selectedOwner = state.selectedClipId?.let { selectedId ->
        project.clips.firstOrNull { clip ->
            clip.id == selectedId && clip.textOverlays.any { it.id == overlayId }
        }
    }
    if (selectedOwner != null) {
        return selectedOwner.id.takeIf { ownerId -> timeline.entries.any { it.clip.id == ownerId } }
    }
    return timeline.entries.asSequence()
        .flatMap { entry -> entry.clip.textOverlays.asSequence().map { entry.clip to it } }
        .firstOrNull { (_, overlay) -> overlay.id == overlayId && overlay.projectTextLayerId != null }
        ?.first?.id
        ?: timeline.entries.asSequence()
            .flatMap { entry -> entry.clip.textOverlays.asSequence().map { entry.clip to it } }
            .firstOrNull { (_, overlay) -> overlay.id == overlayId }
            ?.first?.id
}

/** Read the selected overlay's actual absolute project range for UI controls. */
fun EditorViewModel.textOverlayProjectRange(overlayId: String): TextOverlayProjectRange? {
    val project = _state.value.project ?: return null
    return ProjectTextOverlayTimeline.range(project.clips, overlayId, _state.value.selectedClipId)?.let {
        TextOverlayProjectRange(it.startMs, it.endMs)
    }
}

/**
 * Set an overlay's absolute V1 project range. Existing per-clip TextOverlay
 * records are segmented with the canonical composition timeline, keeping every
 * persisted field and the existing preview/export render paths intact.
 */
fun EditorViewModel.updateTextOverlayProjectRange(
    overlayId: String,
    startMs: Long,
    endMs: Long,
    ownerClipId: String? = _state.value.selectedClipId
) {
    val state = _state.value
    val project = state.project ?: return
    val timeline = com.apexstudio.app.data.export.ProjectCompositionTimeline.build(project.clips)
    if (timeline.durationMs <= 0L) return
    val target = resolveTextOverlayOwner(project.clips, ownerClipId, overlayId) ?: return
    val original = target.overlay
    if (timeline.entries.none { it.clip.id == target.clip.id }) return

    // Clamp to the real timeline. Keep the interval non-empty without ever
    // fabricating time beyond the existing composition duration.
    val start = startMs.coerceAtLeast(0L).coerceAtMost(timeline.durationMs - 1L)
    val end = endMs.coerceIn(start + 1L, timeline.durationMs)
    val groupId = original.projectTextLayerId ?: java.util.UUID.randomUUID().toString()
    val segments = ProjectTextOverlayTimeline.segments(project.clips, original.copy(projectTextLayerId = groupId), start, end)
    if (segments.isEmpty()) return
    val segmentsByClip = segments.groupBy { it.clipId }.mapValues { (_, values) -> values.map { it.overlay } }
    val updatedClips = project.clips.map { clip ->
        val withoutOverlay = clip.textOverlays.filterNot { overlay ->
            if (original.projectTextLayerId != null) overlay.projectTextLayerId == original.projectTextLayerId
            else clip.id == target.clip.id && overlay.id == overlayId
        }
        clip.copy(textOverlays = withoutOverlay + segmentsByClip[clip.id].orEmpty())
    }
    if (updatedClips == project.clips) return

    pushUndo()
    _state.update { current ->
        val currentProject = current.project ?: return@update current
        // Avoid applying a stale range over a project whose clip order changed
        // between the synchronous read and state write.
        if (currentProject != project) {
            return@update current
        }
        current.copy(project = currentProject.copy(clips = updatedClips))
    }
    persistProject(refreshLegacyTextStickerFields = true)
}


fun EditorViewModel.updateStickerTiming(stickerId: String, startMs: Long, endMs: Long) {
    _state.update { s ->
        val p = s.project ?: return@update s
        val updated = p.stickers.map {
            if (it.id == stickerId) it.copy(startMs = startMs, endMs = endMs) else it
        }
        s.copy(project = p.copy(stickers = updated))
    }
    persistProject(refreshLegacyTextStickerFields = true)
}


// ---- Sticker library + canvas editing (feature/sticker-library) ----

/**
 * Generic project-sticker updater. [persist] = false during an active
 * drag / pinch gesture (state still updates live for the preview);
 * callers persist once the gesture ends.
 */
fun EditorViewModel.updateSticker(
    stickerId: String,
    persist: Boolean = true,
    transform: (StickerOverlay) -> StickerOverlay
) {
    _state.update { s ->
        val p = s.project ?: return@update s
        // Stickers live at project level (library adds) and can also be
        // attached to individual clips; update wherever the id is found.
        s.copy(
            project = p.copy(
                stickers = p.stickers.map { if (it.id == stickerId) transform(it) else it },
                clips = p.clips.map { clip ->
                    if (clip.stickers.any { it.id == stickerId }) {
                        clip.copy(stickers = clip.stickers.map {
                            if (it.id == stickerId) transform(it) else it
                        })
                    } else clip
                }
            ).syncSharedTimeline(refreshLegacyAnimation = true)
        )
    }
    if (persist) persistProject()
}

fun EditorViewModel.moveSticker(stickerId: String, dx: Float, dy: Float, persist: Boolean = true) =
    updateSticker(stickerId, persist) {
        it.copy(
            x = (it.x + dx).coerceIn(0f, 1f),
            y = (it.y + dy).coerceIn(0f, 1f)
        )
    }

fun EditorViewModel.setStickerSizeScale(stickerId: String, scale: Float, persist: Boolean = true) =
    updateSticker(stickerId, persist) { it.copy(sizeScale = scale.coerceIn(0.1f, 8f)) }

/**
 * Toggles a sticker position keyframe at the current playhead
 * (same 150ms window + pin-current-transform behaviour as
 * [toggleTextKeyframeAtPlayhead]): removes the keyframe near the
 * playhead, or adds one pinning the sticker's interpolated transform
 * at the playhead so dragging the playhead then the sticker moves
 * only that keyframe's offset.
 */
fun EditorViewModel.toggleStickerKeyframeAtPlayhead(stickerId: String) =
    toggleStickerKeyframeAtTime(stickerId, livePlayheadMs())

private fun EditorViewModel.toggleStickerKeyframeAtTime(stickerId: String, playheadMs: Long) {
    val original = _state.value.project ?: return
    val project = original.syncSharedTimeline(importLegacyAnimation = true)
    val item = project.sharedStickerItem(stickerId) ?: return
    val existingTime = item.animationKeyframeTimes().firstOrNull { time ->
        val delta = time - playheadMs
        delta in -150L..150L
    }
    val updatedItem = if (existingTime != null) item.removeAnimationKeyframeAt(existingTime)
        else item.addAnimationKeyframeAt(playheadMs)
    pushUndo()
    val updatedProject = project.updateSharedStickerItem(stickerId) { updatedItem }
    _state.update { state -> if (state.project?.id == original.id) state.copy(project = updatedProject) else state }
    persistProject()
}

/** Toggle a keyframe for a clip-owned sticker using that clip's output-local clock. */
fun EditorViewModel.toggleClipStickerKeyframeAtPlayhead(ownerClipId: String, stickerId: String) {
    val project = _state.value.project ?: return
    val owner = project.clips.firstOrNull { it.id == ownerClipId && it.stickers.any { sticker -> sticker.id == stickerId } }
        ?: return
    val matchCount = (project.stickers + project.clips.flatMap { it.stickers }).count { it.id == stickerId }
    if (matchCount != 1) return
    val localTime = ProjectStickerTimeline.clipOutputTimeAtProjectTime(
        project.clips,
        owner.id,
        livePlayheadMs(),
    ) ?: return
    toggleStickerKeyframeAtTime(stickerId, localTime)
}

/**
 * Moves a sticker keyframe to a new timeline position (from diamond
 * drag on the timeline sticker lane).
 */
fun EditorViewModel.moveStickerKeyframe(stickerId: String, keyframeId: String, newTimeMs: Long) {
    val original = _state.value.project ?: return
    val project = original.syncSharedTimeline(importLegacyAnimation = true)
    val legacy = (project.stickers + project.clips.flatMap { it.stickers })
        .firstOrNull { it.id == stickerId } ?: return
    val oldTime = legacy.keyframes.keyframes.firstOrNull { it.id == keyframeId }?.timeMs ?: return
    pushUndo()
    val updatedProject = project.updateSharedStickerItem(stickerId) {
        it.moveAnimationKeyframe(oldTime, newTimeMs.coerceAtLeast(0L))
    }
    _state.update { state -> if (state.project?.id == original.id) state.copy(project = updatedProject) else state }
    persistProject()
}

/** Move a clip-attached sticker keyframe from project time to its clip-local output clock. */
fun EditorViewModel.moveClipStickerKeyframe(
    ownerClipId: String,
    stickerId: String,
    keyframeId: String,
    projectTimeMs: Long,
) {
    val project = _state.value.project ?: return
    val owner = project.clips.firstOrNull { it.id == ownerClipId && it.stickers.any { sticker -> sticker.id == stickerId } }
        ?: return
    val matchCount = (project.stickers + project.clips.flatMap { it.stickers }).count { it.id == stickerId }
    if (matchCount != 1) return
    val localTime = ProjectStickerTimeline.clipOutputTimeAtProjectTime(
        project.clips,
        owner.id,
        projectTimeMs,
        allowEndBoundary = true,
    ) ?: return
    moveStickerKeyframe(stickerId, keyframeId, localTime)
}

// ---- Text mask + mask keyframes (Text Reveal template) ----

/**
 * Sets/replaces the mask on a text overlay. Mask keyframes are kept:
 * they ride on the new mask's shape/feather, only the centre is
 * animated. Removing the mask also drops its keyframes (a mask with
 * no shape has nothing to animate).
 */
fun EditorViewModel.updateTextMask(
    clipId: String,
    overlayId: String,
    mask: VideoMask?
) {
    updateTextOverlay(clipId, overlayId) { ov ->
        if (mask == null) ov.copy(mask = null, maskKeyframes = emptyList())
        else ov.copy(mask = mask)
    }
}

/**
 * Toggles a mask-centre keyframe at the current playhead (same 150ms
 * window as the transform strips): removes the keyframe near the
 * playhead, or adds one pinning the mask's interpolated centre at
 * the playhead — so the user can park the playhead mid-reveal,
 * drag the wipe, and pin it there. No-op when the overlay has no mask.
 */
fun EditorViewModel.toggleTextMaskKeyframeAtPlayhead(clipId: String, overlayId: String) {
    val clip = _state.value.project?.clips?.firstOrNull { it.id == clipId } ?: return
    val overlay = clip.textOverlays.firstOrNull { it.id == overlayId } ?: return
    if (overlay.mask == null) return
    val playheadMs = livePlayheadMs()
    val existing = overlay.maskKeyframes.firstOrNull {
        kotlin.math.abs(it.timeMs - playheadMs) <= 150L
    }
    if (existing != null) {
        updateTextOverlay(clipId, overlayId) { ov ->
            ov.copy(maskKeyframes = ov.maskKeyframes.filter { it.id != existing.id })
        }
    } else {
        val centre = overlay.effectiveMaskAt(playheadMs) ?: return
        val kf = TextMaskKeyframe.at(playheadMs, centre.centerX, centre.centerY)
        updateTextOverlay(clipId, overlayId) { ov ->
            val without = ov.maskKeyframes.filter { it.timeMs != playheadMs }
            ov.copy(maskKeyframes = (without + kf).sortedBy { it.timeMs })
        }
    }
}

/**
 * Moves a mask keyframe to a new timeline position (from diamond
 * drag on the timeline text lane's gold mask strip).
 */
fun EditorViewModel.moveTextMaskKeyframe(
    clipId: String,
    overlayId: String,
    keyframeId: String,
    newTimeMs: Long
) {
    updateTextOverlay(clipId, overlayId) { ov ->
        ov.copy(
            maskKeyframes = ov.maskKeyframes.map {
                if (it.id == keyframeId) it.copy(timeMs = newTimeMs.coerceAtLeast(0L)) else it
            }.sortedBy { it.timeMs }
        )
    }
}

/**
 * One-tap "Text Reveal" template (CapCut-style): at the playhead,
 * adds an editable "Beautiful" text clip, the original walking-cat
 * sticker on the sticker track above it, and a LINEAR mask on the
 * text keyframed so the text reveals exactly as the cat passes —
 * the mask wipe follows the sticker (sticker-assisted reveal).
 *
 * Everything stays fully editable afterwards: text (word/font/size),
 * sticker (position + its keyframes), mask (shape/feather + its
 * keyframes), durations (trim the text/sticker spans on the timeline).
 *
 * Single undo step for the text part (the clip-level undo stack
 * snapshots clips only — the project-level sticker follows the
 * same rule as any manually added sticker: delete it to remove it).
 * No-op when the project has no clip to attach the text to.
 */
fun EditorViewModel.applyTextRevealTemplate() {
    val proj = _state.value.project ?: return
    val clip = proj.clips.firstOrNull { it.id == _state.value.selectedClipId }
        ?: proj.clips.firstOrNull() ?: return
    val start = livePlayheadMs()
    val duration = TEXT_REVEAL_TEMPLATE_DURATION_MS
    val end = start + duration

    // Walking cat: travels left -> right across the whole frame,
    // starting/ending just off-screen (base x 0.5 + offsets).
    val stickerKeyframes = KeyframeTrack(
        listOf(
            Keyframe(
                id = java.util.UUID.randomUUID().toString(),
                timeMs = start,
                translateX = -0.55f
            ),
            Keyframe(
                id = java.util.UUID.randomUUID().toString(),
                timeMs = end,
                translateX = 0.55f
            )
        )
    ).sorted()
    val sticker = StickerOverlay(
        id = java.util.UUID.randomUUID().toString(),
        symbolOrUri = "",
        category = "animated",
        name = "Walking Cat",
        x = 0.5f,
        y = 0.5f,
        sizeScale = 1.0f,
        startMs = start,
        endMs = end,
        keyframes = stickerKeyframes,
        assetPath = "lottie/walking_cat.json"
    )

    // LINEAR wipe: the kept side is left of the edge, so sweeping
    // centreX -0.1 -> 1.1 reveals the text left-to-right. The wipe
    // leads the cat slightly (cat at -0.05 when the edge is at -0.1;
    // cat at 1.05 when the edge is at 1.1), so the word appears
    // exactly as the cat passes it.
    val mask = VideoMask(
        shape = MaskShape.LINEAR,
        centerX = -0.1f,
        centerY = 0.5f,
        sizeX = 0.3f,
        sizeY = 1.0f,
        feather = 0.15f,
        invert = false,
        opacity = 1f,
        enabled = true
    )
    val maskKeyframes = listOf(
        TextMaskKeyframe.at(start, -0.1f, 0.5f),
        TextMaskKeyframe.at(end, 1.1f, 0.5f)
    )
    val text = TextOverlay.of(
        text = "Beautiful",
        x = 0.5f,
        y = 0.5f,
        sizeScale = 1.8f,
        colorArgb = 0xFFFFFFFFL,
        isBold = true,
        startMs = start,
        endMs = end,
        mask = mask,
        maskKeyframes = maskKeyframes
    )

    pushUndo()
    _state.update { s ->
        val p = s.project ?: return@update s
        s.copy(
            project = p.copy(
                clips = p.clips.map {
                    if (it.id == clip.id) it.copy(textOverlays = it.textOverlays + text) else it
                },
                stickers = p.stickers + sticker
            ),
            selectedTextOverlayId = text.id
        )
    }
    persistProject(refreshLegacyTextStickerFields = true)
}

/** Duration of the Text Reveal template effect (matches the ~2s Reel). */
const val TEXT_REVEAL_TEMPLATE_DURATION_MS = 2000L

fun EditorViewModel.rotateSticker(stickerId: String, deltaDeg: Float, persist: Boolean = true) =
    updateSticker(stickerId, persist) {
        it.copy(rotationDeg = (it.rotationDeg + deltaDeg) % 360f)
    }

fun EditorViewModel.removeSticker(stickerId: String) {
    val project = _state.value.project ?: return
    if (project.stickers.none { it.id == stickerId } && project.clips.none { clip -> clip.stickers.any { it.id == stickerId } }) return
    pushUndo()
    _state.update { s ->
        val p = s.project ?: return@update s
        val cleared = s.copy(
            project = p.copy(
                stickers = p.stickers.filterNot { it.id == stickerId },
                clips = p.clips.map { clip ->
                    clip.copy(stickers = clip.stickers.filterNot { it.id == stickerId })
                }
            )
        )
        if (s.selectedStickerId == stickerId) cleared.copy(selectedStickerId = null) else cleared
    }
    persistProject(refreshLegacyTextStickerFields = true)
}

fun EditorViewModel.setStickerCrop(
    stickerId: String,
    left: Float,
    top: Float,
    right: Float,
    bottom: Float
) = updateSticker(stickerId) {
    it.copy(cropLeft = left, cropTop = top, cropRight = right, cropBottom = bottom)
}

fun EditorViewModel.setStickerCropTarget(stickerId: String?) =
    _state.update { it.copy(stickerCropTargetId = stickerId) }

fun EditorViewModel.setStickerCutout(stickerId: String, shape: String) =
    updateSticker(stickerId) { it.copy(cutoutShape = shape) }

/** Add a bundled or downloaded sticker to a main-track video clip for preview and export. */
fun EditorViewModel.addStickerAsset(assetPath: String, name: String, category: String) {
    if (assetPath.isBlank()) return
    val state = _state.value
    val project = state.project ?: return
    val targetClip = state.selectedClipId?.let { selectedId ->
        project.clips.firstOrNull {
            it.id == selectedId && it.type == com.apexstudio.app.domain.model.ClipType.VIDEO && it.trackIndex == 0
        }
    } ?: project.clips.firstOrNull {
        it.type == com.apexstudio.app.domain.model.ClipType.VIDEO && it.trackIndex == 0
    } ?: return
    val clipStart = targetClip.timelineOffsetMs.coerceAtLeast(0L)
    val (startMs, endMs) = defaultOverlayWindow(
        livePlayheadMs(), clipStart,
        clipStart + targetClip.effectiveDurationMs().coerceAtLeast(1L)
    )
    pushUndo()
    val newSticker = StickerOverlay(
        symbolOrUri = "",
        category = category,
        name = name,
        assetPath = assetPath,
        x = 0.5f,
        y = 0.5f,
        // Sticker side is 0.30 x frame height; on a portrait frame
        // scale 1.0 covers over half the frame width and the dashed
        // selection box dwarfs the sticker art. Start smaller there;
        // pinch/handle resize stays manual.
        // Unknown aspect (legacy project): middle size, never the
        // full landscape size on what may be a portrait frame.
        sizeScale = when {
            project.videoAspectRatio == null -> 0.85f
            project.videoAspectRatio < 1f -> 0.7f
            else -> 1f
        },
        opacity = 1f,
        startMs = startMs,
        endMs = endMs
    )
    _state.update { st ->
        val proj = st.project ?: return@update st
        if (proj.clips.none { it.id == targetClip.id && it.type == com.apexstudio.app.domain.model.ClipType.VIDEO && it.trackIndex == 0 }) {
            return@update st
        }
        st.copy(
            project = proj.copy(clips = proj.clips.map { clip ->
                if (clip.id == targetClip.id) clip.copy(stickers = clip.stickers + newSticker) else clip
            }),
            selectedStickerId = newSticker.id,
            stickerPanelOpen = false
        )
    }
    persistProject(refreshLegacyTextStickerFields = true)
}
