package com.apexstudio.app.presentation.viewmodel

/** Stubbed opacity controller: real API adaptation pending. */
fun EditorViewModel.setClipOpacityLive(clipId: String, opacity: Float) {}
fun EditorViewModel.commitClipOpacityLive(clipId: String) {}
fun EditorViewModel.addClipOpacityKeyframeAt(clipId: String, timeMs: Long) {}
fun EditorViewModel.removeClipOpacityKeyframeAtPlayhead(clipId: String) {}
fun EditorViewModel.clipHasOpacityKeyframe(clipId: String): Boolean = false
fun EditorViewModel.clipOpacityAtPlayhead(clipId: String): Float = 1f
