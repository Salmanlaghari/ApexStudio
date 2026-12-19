# Transition Segment Cache (CapCut-style bridge preview)

Date: 19 Dec 2026. Status: **device-unverified** until Prince passes the
phone acceptance test below. CI green / merged is not proof.

## Root cause being fixed

The old transition preview built one padded `EditedMediaItemSequence`
per clip over the **whole** project timeline and played it with
`CompositionPlayer` + `MultipleInputVideoGraph`. The compositor only
composites while **every** input has a queued frame, so on a long
timeline (Prince's 5+ hour project) N inputs / decoder starvation made
the junction go black and hang. Export was fine because Transformer
waits patiently offline. A paused first build also had a
play-until-first-frame race.

## Architecture

- `TransitionSegmentPlanner.partition(plan)` splits the project
  timeline into alternating segments: source non-overlap heads and
  bridge windows (each transition's overlap, typically ~0.5s).
  Contiguous, zero-length segments omitted, total == `plan.durationMs`.
- Each bridge is rendered **offline** by Media3 Transformer into a
  cache MP4 (`cacheDir/transition-segments/`, atomic rename, 256 MB
  LRU cap). The bridge composition has exactly **2 inputs** (outgoing
  tail + incoming head, exact overlap source windows) and reuses the
  same `PackedTransitionGlEffect`, `ProjectTransitionCompositorSettings`
  and per-clip preview effects as preview/export, with audio hard-cut
  at the midpoint. Preview == export shader by construction.
- Cache key = SHA-256 over both clip ids/uris, bridge source windows,
  transition type/duration, output size, both clips' persisted fields
  and an effects fingerprint (filter/FX/adjustments/grade/aspect).
- Preview playback is a **single ExoPlayer playlist**:
  `[Clip A head, bridge MP4, Clip B head, bridge, Clip C ...]`.
  Position mapping is a pure function
  (playlist index+offset <-> project ms) used by the clock, seek,
  scrub and stall watchdog. Source heads carry the clip's live preview
  effects via `setVideoEffects`; bridges play graph-free because
  effects are baked. Volume follows the same split; mute stays live.
- While a bridge re-renders (effect edit), the old playlist keeps
  playing. If a bridge render fails on first build, preview falls back
  to the hard-cut source player with a notice; export still renders
  the transition. Black/hang is never the fallback.
- The old N-sequence composition path is no longer the preview
  default. `buildProjectTransitionPreviewComposition` remains for the
  2-input bridge composition; export is untouched.
- Picker: preview progress is quantized to a 1/24 grid so the ~16ms
  animation tick no longer cancels the in-flight frame render; the
  previous frame stays until a valid new one lands.

## Honest limits

- Device-unverified: no phone test yet (see acceptance test).
- First render of a junction takes time (offline Transformer over the
  overlap window at <=640px wide). Until it lands, the source
  hard-cut preview shows; the junction becomes real once cached.
- Bridge effects are **baked**: dragging a filter/adjustment slider
  updates source heads live, but the ~0.5s bridge updates only after
  the debounced re-render finishes.
- Animated effects (keyframes/mask/pin-sway) in a bridge sample at the
  correct project time (presentation origin = transition start). On
  source heads they use the same effect list as before; exact
  ExoPlayer presentation-time semantics are device-unverified.
- `PackedTransitionGlEffect` still hardcodes `#version 300 es` /
  GLES30 calls; no ES2 GLSL fallback was added (the existing shader
  architecture does not allow a safe drop-in). `retainOutputFrame()`
  ES2-safe path from #532 is untouched.
- Eligibility/notice logic is unchanged: speed curves, compare modes,
  cover text, global stickers/drawings/signature and unsupported
  transition types still show the honest "won't play in preview, will
  be in export" notice instead of a fake preview.

## Prince phone acceptance test

1. Open the long project, play through a DISS junction: no black, no
   hang, dissolve visible.
2. Transition picker preview: not black, animates.
3. Pause exactly on a junction, seek in/out of it: frame visible,
   no black scrim stuck.
4. Play 40s across multiple junctions: smooth, playhead correct.
5. Export the same range: transition matches preview.

## Hang fix + polish (19 Dec 2026 evening, device-unverified)

Prince: transition works but "LV 1" and "transition lagane ke bad video
hang kar deta hai". Root causes in code: playlist install awaited ALL
bridge renders serially before `setMediaItems`; any effects-fingerprint
change re-rendered every bridge; the full playlist rebuild rebuffered
and reset position; picker duration slider re-decoded boundary frames
per step and every visible card thumbnail rendered in parallel.

Fix: hard-cut fallback playlist (midpoint Source halves) or cached
bridges install immediately on Apply; missing bridges render in the
background nearest-junction-first, windowed around the playhead
(with more than two bridges, far junctions stay hard-cut until
approached; with <= 2 bridges all render nearest-first), and swap in one
junction at a time via `replaceMediaItems` with position preserved.
A swap defers while playback is inside that junction. Fingerprint
intensities are quantized (0.05 grid) and a stale bridge stays playing
until its replacement is ready. Rendering shows a non-blocking
"Preparing transition preview… video keeps playing" notice. Picker:
Applied badge vs selected check, current-transition status line,
duration +/- steppers, one-tap Remove, thumbnail renders capped at 2
concurrent, duration slider no longer reloads boundary frames.
