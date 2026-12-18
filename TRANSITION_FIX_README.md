# ApexStudio — Transition Junction Black Screen: Real Fix

Repo: `Salmanlaghari/ApexStudio` (public), inspected at `main` / `74692d8`.
Package: `com.apexstudio.app`. Ye pack usi architecture ke liye hai — koi generic
sample app / placeholder renderer nahi.

---

## 1. Asli root cause (renderer + surface + player clock — teeno, lekin order ye hai)

### A. Renderer / compositor (primary)
Preview aur export DONO `PackedTransitionGlEffect(plan)` use karte hain:
- `data/export/ProjectTransitionPreviewComposition.kt:158`
- `data/export/ExportEngine.kt:1151`

Iska input `ProjectTransitionCompositorSettings` ka **2W × H packed texture** hai
(`ProjectTransitionCompositorSettings.kt:16-17`); compositor har frame ko
**transparent black (0,0,0,0)** se clear karta hai aur hidden input ka
`alphaScale = 0` hota hai (`:24-45`). Har sequence ko poori plan duration tak
`addGap()` se pad kiya jata hai (`ProjectTransitionPreviewComposition.kt:64-70`),
taake Media3 `MultipleInputVideoGraph` ke "har registered input ka frame queued
hona chahiye" rule ke chalte composite ruke na. In gap/padding frames se **dono
halves transparent-black** aa sakte hain jab tak asli decoders junction par catch
up karte hain.

`PackedTransitionGlEffect.kt:338-344` ka freeze fallback sirf **ek** half missing
hone par kaam karta tha. Dono halves empty hone par control `mix(a, b, p)`
(`:345-346`) mein gaya, `a = b = (0,0,0,0)`, aur `:422` par `fragColor.a = 1.0`
ne use **opaque black** bana diya. GL Pro ka rewrite wrapper bhi aisa hi tha
(`PackedTransitionShaderSource.kt:79-90`: else branch sirf `fragColor.a = 1.0`).
Natija: junction par poore transition window ke liye black, phir decoders ke
aate hi picture wapas. Yehi "exact usi jagah, kuch second black, phir sahi" hai.

**Player clock galat nahi tha** — `presentationTimeUs / 1000` se project time
sahi nikalta hai; `ProjectTransitionTimeline` ka half-open overlap plan bhi sahi
hai (`:135-145` duration clamp, `:165-180` windows). Masla frame **content** ka
tha, timestamp ka nahi.

### B. Surface / picker preview
Picker CPU `TransitionCompositeMath` (export shader ki replica) aur GL Pro ke
liye `TransitionPickerGlRenderer` offscreen EGL use karta hai. `glFrameAt`
(`TransitionStillPreview.kt:54-78`) GL failure par `null` return karta tha, aur
`TransitionPickerSheet.kt` ke dono call sites (`:640` area aur `:790` area) `null`
ya mostly-black bitmap ko seedha Compose ko de dete the → picker preview black.
`TransitionPickerGlRenderer.kt:98-101` (`eglMakeCurrent` fail) bhi yahi deta hai.

### C. Legacy single-item export path (doosra black source)
`ExportEngine.kt:1874` `GlTransitionAdapterEffect` lagata hai. Is path mein sirf
EK decoded frame hai, isliye `GlTransitionPro.kt:186-200` **`uTo` = 1x1 opaque
black texture** banata hai aur `uFrom` = current frame. Har do-input gl-transitions
shader is window mein black ki taraf dissolve hota hai — designed fade nahi,
galat black junction.

### D. "Stuck" / failover black gap
`EditorScreen.kt:1960-1985` ka stall watchdog pehle hi stall par
`transitionPreviewPlayer = null` kar deta hai. Clock source ExoPlayer ko wapas
jata hai, aur `EditorPlaybackBinding.kt:22-29` ka purana bind
`setMediaItem -> prepare -> seekTo` decoder ko position 0 par prepare karke
phir seek karta tha → junction par naya MediaItem bind + decoder restart =
seconds-long black gap, aur kabhi stuck feel.

### Design (bug NAHI) — requirement #3
`PackedTransitionGlEffect` ke **uType 5 (fade_black / dip_black)** aur **uType 6
(fade_white / flash)** branches intentionally solid midpoint dete hain
(`:382-385`). Unhein badla nahi gaya. Baqi 16 branches kabhi black output nahi
karni chahiye — ab guard iski guarantee karta hai.

---

## 2. Fix ka core logic (real, koi placeholder nahi)

1. **`PackedFrameGuard.kt`** — pure policy: half ki **alpha** (RGB nahi) batati
   hai ke frame aaya ya nahi. 4 states: `BOTH_PRESENT / ONLY_A / ONLY_B /
   BOTH_MISSING`. Sirf `BOTH_MISSING` par retained frame use hota hai. Saath mein
   EK hi `progressAt(projectTimeMs, startMs, durationMs)` jo preview aur export
   dono call karein, aur `clampedOverlapMs` jo picker/timeline clamp ka shared
   rule hai.
2. **`PackedTransitionGlEffect.kt`** — `lastFrameTexture` (grey 128 init,
   **kabhi black nahi**), har successful `drawFrame` ke baad
   `glCopyTexSubImage2D` se output framebuffer copy (GLES30 read-FBO query ke
   saath). Builtin shader aur GL Pro wrapper dono `uLastFrame` (unit 7) bind
   karte hain. Dono halves empty → **pichhla asli frame** repeat, black nahi.
3. **`PackedTransitionShaderSource.kt`** — wrapper ka else branch ab
   `texture(uLastFrame, vTexCoord)` se real frame deta hai, alpha 1.0 ke saath.
4. **`TransitionPickerGlRenderer.kt`** — `uLastFrame` bind karta hai (packed A
   frame), taake picker ka rewrite bhi guarded rahe.
5. **`TransitionStillPreview.frameAtSafe(...)`** — GL Pro offscreen fail/black ho
   to SAME A/B frames par `TransitionCompositeMath` crossfade (exact export
   math), phir verified A still. Picker kabhi black bitmap na de.
6. **`GlTransitionPro.kt`** — legacy single-item path sirf `dip`/`black` ids ke
   liye black `uTo`; baqi sab `PassthroughFallback` = honest hard cut (black
   nahi). Asli A/B transitions packed composition se hi jati hain.
7. **`EditorPlaybackBinding.kt`** — `setMediaItem(item, startPositionMs)` ek hi
   atomic bind; prepare ke baad alag seek nahi → decoder ek hi dafa start.
8. **`TransitionPreviewHelpers.transitionStallRecovery`** — pehle 2 stall par
   SAME CompositionPlayer ko re-seek (surface/GL bachao), 3rd par failover. Isse
   junction par player swap + black gap nahi banta.

**Preview == Export:** dono `PackedTransitionGlEffect` + ek hi `Plan` + ek hi
`progressAt` + ek hi rewrite use karte hain; guard un dono par lagu hota hai.
CPU picker bhi `TransitionCompositeMath` se usi shader math ka replica hai.

---

## 3. File mapping (konsi file kahan REPLACE / NEW)

| Pack mein file | Action | Repo path |
|---|---|---|
| `README.md` | NEW | root par `TRANSITION_FIX_README.md` |
| `data/gl/PackedFrameGuard.kt` | **NEW** | `app/src/main/java/com/apexstudio/app/data/gl/PackedFrameGuard.kt` |
| `data/gl/PackedTransitionShaderSource.kt` | REPLACE | `app/src/main/java/com/apexstudio/app/data/gl/PackedTransitionShaderSource.kt` |
| `data/gl/PackedTransitionGlEffect.kt` | REPLACE | `app/src/main/java/com/apexstudio/app/data/gl/PackedTransitionGlEffect.kt` |
| `data/gl/GlTransitionPro.kt` | REPLACE | `app/src/main/java/com/apexstudio/app/data/gl/GlTransitionPro.kt` |
| `data/gl/TransitionPickerGlRenderer.kt` | REPLACE | `app/src/main/java/com/apexstudio/app/data/gl/TransitionPickerGlRenderer.kt` |
| `data/export/TransitionStillPreview.kt` | REPLACE | `app/src/main/java/com/apexstudio/app/data/export/TransitionStillPreview.kt` |
| `data/export/TransitionPreviewHelpers.kt` | REPLACE | `app/src/main/java/com/apexstudio/app/data/export/TransitionPreviewHelpers.kt` |
| `ui/screens/editor/EditorPlaybackBinding.kt` | REPLACE | `app/src/main/java/com/apexstudio/app/ui/screens/editor/EditorPlaybackBinding.kt` |
| `app/src/test/java/com/apexstudio/app/data/gl/TransitionBlackFixTest.kt` | **NEW** | same path |
| `app/src/main/assets/transition_fix_contract.json` | **NEW** | same path |

Sirf `.kt` / `.json` / `.md` — koi script, binary ya executable nahi.

### 3 edit jo existing files mein chhote hunge (full replace nahi)

**(1) `ui/screens/editor/TransitionPickerSheet.kt` → `PickerTransitionPreview`**
`LaunchedEffect(effectivePreview, builtinIndex, glId, progress)` ke andar:
```kotlin
// PURANA (hata do)
val rendered = withContext(Dispatchers.Default) {
    when {
        builtinIndex != null -> preview.frameAt(builtinIndex, progress)
        glId != null -> preview.glFrameAt(context.applicationContext, glId, progress)
        else -> null
    }
} ?: return@LaunchedEffect

// NAYA
val ctx = context.applicationContext
val rendered = withContext(Dispatchers.Default) {
    preview.frameAtSafe(ctx, builtinIndex, glId, progress)
}
```
Baad wala `intentionalBlack = builtinIndex == 5 && progress in 0.35f..0.65f`
**waisa hi rakho** — fade-to-black midpoint design hai.

**(2) `TransitionPickerSheet.kt` → `TransitionCardThumbnail`**
```kotlin
// PURANA
val full = when {
    builtinIndex != null -> preview.frameAt(builtinIndex, 0.5f)
    transitionId.startsWith("glpro_") -> preview.glFrameAt(context.applicationContext, transitionId.removePrefix("glpro_"), 0.5f)
    else -> null
} ?: return@withContext null

// NAYA
val glId = transitionId.takeIf { it.startsWith("glpro_") }?.removePrefix("glpro_")
val full = preview.frameAtSafe(context.applicationContext, builtinIndex, glId, 0.5f)
```

**(3) `ui/screens/editor/EditorScreen.kt` → watchdog (~1960-1985)**
`transitionPlaybackStalled(...)` true aane par:
```kotlin
// PURANA: turant teardown
transitionPreviewReady = false; transitionPreviewFailed = true
transitionPreviewPlayer = null

// NAYA
val action = com.apexstudio.app.data.export.transitionStallRecovery(
    stalled = true, consecutiveStalls = ++stallCount
)
when (action) {
    com.apexstudio.app.data.export.TransitionStallRecovery.RESEEK -> {
        player.seekTo(positionMs)      // SAME GL player / surface
        lastAdvanceAtMs = nowMs
    }
    com.apexstudio.app.data.export.TransitionStallRecovery.FAILOVER -> {
        Log.e("EditorScreen", "Transition preview stalled at $positionMs ms; using source player")
        transitionPreviewReady = false
        transitionPreviewFailed = true
        transitionPreviewPlayer = null
        vm.setPreviewOnlyError("The transition couldn't play in preview. It will still be in your exported video.")
        return@LaunchedEffect
    }
    else -> Unit
}
```
`var stallCount = 0` loop se pehle; `positionMs > lastPositionMs` par
`stallCount = 0` reset karo.

`ExportEngine.kt` mein koi edit nahi — adapter khud policy apply karta hai.

---

## 4. Test cases

### Unit / JVM
`./gradlew :app:testDebugUnitTest` — `TransitionBlackFixTest.kt` (10 tests):
1. alpha → 4 states (0.49 par `BOTH_MISSING`)
2. sirf `BOTH_MISSING` ko last frame chahiye
3. sirf uType 5/6 solid midpoint; 0..17 ke baqi sab false
4. `progressAt` half-open window (0 / 0.5 / 1 / clamp)
5. `clampedOverlapMs` handle se zyada na ho
6. preview/export clock match (33ms tolerance)
7. legacy `dip`/`black` allowlist
8. rewrite mein `uLastFrame` + non-black else branch
9. builtin shader mein both-missing guard + `glCopyTexSubImage2D`
10. stall recovery: NONE → RESEEK ×2 → FAILOVER

Existing tests bhi re-run karo (regression):
`PackedTransitionShaderSourceTest`, `TransitionCompositeMathTest`,
`ProjectTransitionTimelineTest`, `ProjectTransitionCompositorSettingsTest`,
`ProjectTransitionPreviewCompositionTest`, `TransitionPlaybackStallTest`,
`TransitionPreviewHelpersTest`, `TransitionGlLifecycleTest` (androidTest).

### Manual / device
1. 2 clips, 500ms `cross_dissolve` → junction par black NAHI; A/B blend.
2. `wipe_left`, `slide_left`, `zoom_blur`, `glitch`, `pixelize`, `crosswarp`,
   `doorway` — kisi mein black na aaye.
3. `fade_black`: beech poora black (design), start/end clean.
4. `fade_white` / `flash`: beech poora white (design).
5. GL Pro (`glpro_*`) picker → live preview + card thumbnail dono par real frames.
6. Export karke preview se frame-by-frame compare (junction ±500ms) → same result.
7. Clip handle chhota (trim = cut) → `plannedDurationMs` 0 → hard cut, black nahi.
8. Junction ke andar/ bahar 10× seek → stuck nahi; re-seek same player.
9. Rotation / background→foreground → surface recreate par black na rahe.
10. Rapid apply/remove 10×, aur "Apply to All" → crash / black gap nahi.
11. Legacy single-item export (`transitionGlId` non-dip) → hard cut, black nahi.
12. Low-end (Helio G200 class) 640-wide preview tier par first-frame timeout
    failover → source player atomic bind, black gap na ho.

---

## 5. Limitation / notes
- `lastFrameTexture` GLES3 (`#version 300 es` shaders pehle se hain) use karta
  hai; `GLES30.glGetIntegerv(GL_DRAW_FRAMEBUFFER_BINDING)` se current FBO read
  framebuffer ke taur par bind karke copy hoti hai. Agar kisi device par copy
  fail ho to neutral grey init frame black se bachata hai (GL error check karein).
- `uLastFrame` unit 7 fixed hai; `TransitionGlSupport.bindManifestParameters`
  unit 1 se shuru hota hai, isliye collision nahi. Agar kisi shader mein 6+ aur
  sampler ho to unit badlein aur contract JSON update karein.
- Legacy single-item path mein ab non-dip GL Pro transitions hard cut hain —
  ye compromise nahi, sach hai: wahan doosra decoded frame hai hi nahi. Asli
  A/B transitions hamesha packed composition se render hoti hain.
