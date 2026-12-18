> **Note (integration, 18 Dec 2026):** ye audit purane head `1ede839` (PR #523) par hai. Us ke baad PR #521, #524, #525, #526 aur #527 merge ho chuke hain — report ke head/status ko current main na samjha jaye. B02/B03 fixes current main par adapt karke lagaye gaye.

# ApexStudio — Full Repo Audit (19 Dec 2026)

Scope: cloned `main`, bug hunt, code health, and a feature-by-feature audit of
Future / Experience / Smoothness / Colours / Themes / Wallpaper / Filters /
Effects / Transitions / everything else. Fixes were applied to the clone; this
file documents what was found, what changed and what is still unproven.

---

## 0. Snapshot & verdict

| Item | Value |
|---|---|
| HEAD | `1ede839` — Merge PR #523 `fix/jvm-suite-fork-isolation` (18 Dec 2026 17:06 +0500) |
| Earlier correction | Pehle maine `74692d8` (15 Dec) bola tha; wo aapke GitHub page ka snapshot tha, clone ka actual head `1ede839` hai |
| Files | 4923 total · 1244 `.kt` · 678 main-source `.kt` · 540 test-source files · 46 androidTest · 293 `.glsl` · 270 `.cube` · 2492 `.webp` |
| Modules | `:app`, `:feature:camerakit`, `:gpuimage-native`, `buildSrc` |
| Toolchain (actual) | Gradle 8.11.1 · AGP 8.7.3 · Kotlin 2.1.0 · Compose BOM 2024.12.01 · minSdk 26 · target/compileSdk 36 · CI JDK 21 (Java 17 source/target) |
| Working tree | 27 changed/untracked entries: transition fix + 10 diagnostics + README + workflow + premium UI + this audit |

**Verdict:** static checks mein **koi compile-level broken Kotlin nahi mila**
(package/path mismatch 0, duplicate top-level types 0, internal imports resolve,
`TODO()`/`NotImplementedError` 0 in main source). Asli masle the: ek **high**
(transition black screen — pehle fix ho chuka), **10 silent-failure catches**,
**6 stale/contradictory README claims**, aur **2 delivered packs ka clone mein
apply na hona**. Ye sab is turn mein fix ho gaye. Baqi "gaps" product limits aur
device-verification ki kami hain, code tootne ki nahi — unhe neeche alag rakha hai.

---

## 1. Method & its limits (seedhi baat)

**Chalaya:**
- Python static scans over 1244 `.kt` + docs + manifests (stubs, empty catches,
  `!!`, runBlocking, Thread.sleep, GlobalScope, duplicate declarations,
  package-vs-path, internal import symbols, asset/manifest counts).
- `python3 -m unittest discover -s scripts/tests -p 'test_*.py'` → **48 tests OK**.
- `python3 scripts/verify-ai-models.py` → **13 pinned assets, SHA-256 OK**.
- Workflow ke 11 fix-presence guards against real clone → **11/11 OK**.
- `apk-build.yml` YAML parse → valid, 1 job, 19 steps.
- `git status` / targeted diffs / brace-balance on every patched Kotlin file.

**Nahi chala (isliye "device proven" ka claim nahi):**
- `./gradlew :app:assembleDebug` — `services.gradle.org/.../gradle-8.11.1-bin.zip` → **HTTP 403**; koi Android SDK nahi; JDK 11 (JDK 17/21 chahiye); 437 MB free disk; NDK/GStreamer toolchain nahi.
- Isliye `:app:compileDebugKotlin`, 941 JVM/Compose tests, instrumentation run,
  actual APK, device screenshot, performance measurement aur preview/export
  pixel parity **yahan verify nahi hue**. CI (`android-build.yml` + `apk-build.yml`)
  aur aapka phone hi authoritative hain. `TODO.md` ka aik unchecked item bhi yahi
  kehta hai (unke sandbox mein Java 21 without `javac`); hamara blocker alag hai.

---

## 2. Feature-by-feature audit

Legend: ✅ implemented in code · 🟡 partial / conditional · ❌ not built · ⚠️ device-unverified

| Area | Status | Evidence (file / count) | Honest gap |
|---|---|---|---|
| **Future** | ✅ | `ui/screens/editor/UpcomingFramesPreviewOverlay.kt` — "UPCOMING FRAMES", 4 frame cards, "Preview 3s"; `TODO.md` [x] says extraction starts even when composed hidden, cards seek real playhead and play the real snippet | Frame extraction ka silent catch ab log hota hai; playback parity device par check karni hai ⚠️ |
| **Experience** | 🟡 | `data/preview/PreviewQualityController.kt` (MODERATE throttling); koi literal "Experience" screen nahi. `docs/editor-approved-layout-device-check.md` kehta hai "every feature horizontal" **abhi satisfy nahi** | Native selectors / permission / share system UI; legacy `More` tools sab migrate nahi hue |
| **Smoothness** | ✅ + ⚠️ | `plan.md` = "cinematic glass transport deck", "avoid re-composition-heavy effects during playback"; `EditorScreen.kt:528` suspend read (no runBlocking); baseline-profile plugin + `generateReleaseBaselineProfile` in `app/build.gradle.kts`; `android.enableR8.fullMode=true`; `PAGE_ALIGNMENT_16K` bundletool check in CI; `docs/preview-shader-precompilation-deferral.md` | **Import→first-preview latency fix nahi establish hua** (`docs/remaining-requests-audit.md:19`); `ProjectRepository.loadAllNow()` `runBlocking` API hai par koi production caller nahi; `Thread.sleep(800L)` sirf `Dispatchers.IO` par with interrupt handling → benign. 0 `GlobalScope`, 4 `runBlocking` (3 utility/docs), 1 TODO comment |
| **Colours** | ✅ | 33³ generated LUT with trilinear interpolation, 5-point R/G/B/luminance curves, combined SDR grade, real Before/After project-timeline double render, 270 `.cube` assets, 62 offline workspace looks | HDR / unknown transfer / unverified pixel formats fail closed with reason; "Export timeline with grade" needs verified-SDR preflight; device codec parity ⚠️ |
| **Themes** | ✅ | `ui/theme/AppThemeOption.kt` → `NEON, LIGHT, VIOLET, EMBER` (4 palettes); `SettingsScreen.kt:578` iterates `ApexThemeOption.entries`; `AdvancedSettingsPanel.kt:101` sirf LIGHT/default toggle | "Theme derived from a LUT palette" ❌ (`NOVA_PARITY_AUDIT_2026-12-16.md`) |
| **Wallpaper** | ✅ | `data/background/WallpaperCatalogRepository.kt` (SHA-checked catalog), `WallpaperChromaPanel.kt`, `BackgroundReplaceEngine.kt` wallpaper mode, `remote-assets/backgrounds/apexstudio-wallpapers-vol-01.zip` | Wallpaper pack on-demand download hai, bundled nahi; UI strings hardcoded English |
| **Filters** | ✅ | `data/filter/FilterManifest.kt` (bundled + `downloaded-lut://` with pinned SHA/size recheck), 62 offline looks (12 originals + 50 authored), 270 `.cube`, strength/exposure/contrast/saturation shared preview/export shader path, decorative swatches labeled as such | Device colour/codec parity unverified; "20+ LUTs" README understated par sahi hai |
| **Effects** | ✅ | `assets/packs/effects/effects.json` = 25; `FxGlEffect.kt` (56 fragment shaders per design notes); 293 `.glsl`; VFX = chromatic split, scan glitch, light leak, vignette, edge glow; `EffectStack.kt`, linear node graph over real per-clip chain | Branching/merging node graph ❌; unsupported overlay/photo combos intentionally block (sahi hai); 240 fps / 10-bit HDR claims nahi |
| **Transitions** | ✅ (fixed) | 123 bundled (189 params) on main; 131-pack (254 total) separate lane PR #506. Fix: `PackedFrameGuard.kt`, `uLastFrame` unit 7, `glCopyTexSubImage2D`, `frameAtSafe`, atomic `setMediaItem(item, startPositionMs)`, RESEEK×2→FAILOVER; `TransitionBlackFixTest.kt` 10 tests; contract JSON | Fade to Black / Flash to White ka solid midpoint **design** hai, bug nahi. Preview=export parity ab shared plan/shader se, lekin device par pixel-diff karna baqi ⚠️ |
| **Keyframes / Timeline** | ✅ | `domain/model/timeline/*`, `VideoTimeline.kt`, `EditorTimelineUi.kt`, centre-fixed playhead, snap (edges/timecodes/markers/beat), haptics, edge auto-scroll, curves (linear/ease/hold/spring/overshoot/bounce/elastic/bezier), keyframe sub-lanes default closed | Cross-clip manual text transform/mask keyframes unsupported → warn + export block (sahi hai) |
| **Masks** | ✅ | 10 modes, feather, invert, keyframes; `MaskGlEffect.kt` | GL configure failure ab log hoti hai (B02) |
| **Stickers / AR** | ✅ | `stickers/manifest.json` = **263** entries, `packs.json` = 6 packs, `stickers/animated/manifest.json` = **22** Lottie + 4 remote on-demand packs; AR `ai_ar_effects_manifest.json` = **644**; `AnimatedStickerRepository.kt` picker↔export same bytes | README "**134 Animated 3D Stickers**" ab current manifests se match nahi karta (B06, owner decision baqi) |
| **Audio** | ✅ | Mixer, trim/split/solo/mute, volume+fades+keyframes, auto-duck, SFX synth, Jamendo Discover (key-gated), offline tracks | Music speed / "Beats" tool nahi; Jamendo key na ho to Discover setup steps |
| **Subtitles / Projects** | ✅ | SRT/WebVTT/ASS import+export (`data/captions/SubtitleFile.kt`), `projects_json_backup` recovery, `.apexproj` strict manifest, `.apexpreset` v1, autosave 30s, undo/redo | — |
| **AI / Community / Camera Kit** | 🟡 | 13 pinned models (`models.lock.json`), on-demand packs, `google-services.json` + `firestore.rules`, Camera Kit token-gated, community tabs, AI content reporting | Optional network features hain → README "Zero cloud" nuance fix kiya (B03). Moderation accuracy / model accuracy device-unverified |
| **Export** | ✅ | `ExportEngine.kt`, `ProjectCompositionExport.kt`, Media3 + FFmpeg + GStreamer, R8 full mode, 16KB alignment, provenance + SHA-256 in CI | GIF / image-sequence / audio-only / frame-range export ❌; visible PiP, project stickers, still-image items, boundary transitions sequential route ko block karte hain |
| **Permissions** | ✅ | `INTERNET, RECORD_AUDIO, MODIFY_AUDIO_SETTINGS, POST_NOTIFICATIONS, CAMERA` — koi `READ_PHONE_STATE` nahi | INTERNET optional features ke liye; isliye "no internet needed" ko precise kiya |

---

## 3. Bug register

| ID | Severity | Finding (file:line) | Status |
|---|---|---|---|
| B01 | **High** | Junction par opaque black: packed texture `(0,0,0,0)` clear + gap-padding frames + `mix(a,b,p)`/`a=1.0`; `PackedTransitionGlEffect.kt:338-344`, `PackedTransitionShaderSource.kt:79-90`, `GlTransitionPro.kt:186-200`; picker `glFrameAt` null→black; watchdog immediate failover + `prepare→seekTo` decoder gap | **Fixed earlier** (11 files, 10 tests, contract). Guards 11/11 OK |
| B02 | **Medium** | **10 silent-failure catches**: `CrashMarker.kt:26`, `BackgroundReplaceEngine.kt:313`, `MatteClipBaker.kt:218`, `MaskGlEffect.kt:329`, `PinSwayGlEffect.kt:178`, `PipOverlayGlEffect.kt:688`, `EditorScreen.kt:2101 & 2119`, `UpcomingFramesPreviewOverlay.kt:105`, `Utils.kt:111` — failures chupke se ignore, black frame / missing thumbnail / stuck speed ka pata hi nahi chalta | **Fixed now** — `Log.w(tag, msg, e)` diagnostics, behavior unchanged. Baqi 142 empty catches cleanup-only (verified) |
| B03 | **Medium** | README contradictions: 6× "COMING SOON" + shipped Installation; "Zero cloud / no internet needed" vs `INTERNET`, `google-services.json`, `firestore.rules`, on-demand packs; "40MB APK" unverified; "Gradle 8.x · AGP 8.7 · Kotlin 2.1 · JDK 17" vs actual 8.11.1 / 8.7.3 / 2.1.0 / CI JDK 21; dead "Latest APK" link (2 tags, koi APK asset nahi); `assembleDebug` without phone flag | **Fixed now** — honest status line, precise on-device wording, exact toolchain, lean-build wording, Actions/Releases download, SDK/JDK requirement |
| B04 | **Medium** | Pichhle turns ke delivered zips (`apk-build.yml`, `PREMIUM_UI_CODE` 4 `.kt`) clone mein apply nahi hue the — "code diya" par repo mein maujood nahi | **Fixed now** — `.github/workflows/apk-build.yml`, `docs/APK_WORKFLOW.md`, `docs/PREMIUM_UI_CODE.md`, `docs/premium_mockup.html`, 4 premium `.kt` clone mein copy |
| B05 | Low | Earlier summary ne clone head `74692d8` bola; actual `1ede839` | **Corrected** in §0 |
| B06 | Low | README "134 Animated 3D Stickers" vs current `stickers/manifest.json` 263 / animated 22 / AR 644; Oct-2026 audit `docs/AUDIT_2026-10-23.md:147` bhi 134 Lottie kehta hai — ho sakta hai on-demand packs ka combined count ho | **Flagged, not changed** — owner ko count confirm karna hoga; guess se number badalna fake fix hota |
| B07 | Low | "3x faster", "Better quality than CapCut/TikTok", "100% FREE forever" marketing claims | Unverifiable, untouched (audit note only) |
| B08 | Info | 132 `!!` in main source, 152 empty catches (142 cleanup), 0 `GlobalScope`, 2 `Thread.sleep` (IO + interrupt-safe), 4 `runBlocking` (ek unused `loadAllNow`), 1 TODO comment, 0 `NotImplementedError`/`TODO()` | Verified as **not broken**; `!!` per-site runtime proof device par hi |
| B09 | Info | "No cloud" nuance: `app/google-services.json`, `firestore.rules`, `INTERNET`, community backend doc, AI reporting | README wording fixed (B03); architecture mein koi badlaav nahi |
| B10 | Open | `docs/remaining-requests-audit.md`: import→preview latency unproven, Cover/Fit runtime unverified, enlarged preview no visual measurement, no generic "Next" action, no social/auth screen, legacy More tools not all horizontal | **Not code bugs** — explicit limits; device + product decision |
| B11 | Info | `TODO.md` last unchecked item: local Gradle blocked (their sandbox: Java 21 no `javac`); hamara sandbox: JDK 11 + Gradle 403 + no SDK | Both recorded; CI authoritative |

**Code-health structure check:** package-vs-path mismatch **0**; duplicate
top-level types **0**; 7 duplicate `private fun` names same package → file-private,
Kotlin mein legal (exact lines verified); internal imports resolve (26
"unresolved-looking" the wildcard imports + `const val`/nested symbols, false
positives); 0 compile-level breakage found by static analysis.

---

## 4. Fixes applied in this audit (clone mein)

| File | Change |
|---|---|
| `README.md` | 6 claims corrected (§ B03) |
| `data/crashlog/CrashMarker.kt` | silent catch → `Log.w("CrashMarker", …)` |
| `data/background/BackgroundReplaceEngine.kt` | image-acquire catch → `Log.w(TAG, …)` |
| `data/segmentation/MatteClipBaker.kt` | image-acquire catch → `Log.w(TAG, …)` |
| `data/effect/MaskGlEffect.kt` | configure catch → `Log.w("MaskGlEffect", …)` |
| `data/effect/PinSwayGlEffect.kt` | configure catch → `Log.w("PinSwayGlEffect", …)` (release cleanup catch unchanged) |
| `data/effect/PipOverlayGlEffect.kt` | clear-pass draw catch → `Log.w(TAG, …)` |
| `ui/screens/editor/EditorScreen.kt` | 2 playback-parameter catches → `Log.w("EditorScreen", …)` |
| `ui/screens/editor/UpcomingFramesPreviewOverlay.kt` | frame-extraction catch → `Log.w("UpcomingFrames", …)` |
| `util/Utils.kt` | timecode parse catch → `Log.w("ApexUtils", …)` |
| `.github/workflows/apk-build.yml` | **NEW** — APK workflow (fix guard, JVM suite, 10-test confirm, zipalign/apksigner, artifact, optional Release) |
| `docs/APK_WORKFLOW.md` | **NEW** — run/download/troubleshooting |
| `ui/screens/editor/premium/*.kt` (4) | **NEW** — Premium Edition Compose design code |
| `docs/PREMIUM_UI_CODE.md`, `docs/premium_mockup.html` | **NEW** — integration guide + exact HTML/CSS reference |
| `docs/FULL_AUDIT_2026-12-19.md`, `docs/audit_findings.json` | **NEW** — ye report + machine-readable findings |

Pehle se maujood 11 transition-fix files aur `TRANSITION_FIX_README.md` untouched
rehne diye (sirf verify kiye).

---

## 5. Verification results (is turn ke baad)

- Python regressions: **48/48 OK**
- Pinned AI models: **13/13 SHA-256 OK**
- Workflow fix-presence guards: **11/11 OK**
- `apk-build.yml`: YAML valid, 19 steps
- Non-cleanup silent catches: **10 → 0** (142 cleanup-only bache)
- Patched `.kt`: brace/paren balance 0 diff; `Log.w` tags sab defined ya literal;
  `EditorScreen.kt` mein `android.util.Log` pehle se imported
- Premium code: 4 files, `package` header, imports in header, balanced braces
- Koi Gradle compile / device run nahi → §1 limits

---

## 6. Future / remaining (repo ke apne audits se, maine kuch nahi chupaya)

- GIF / image-sequence / audio-only export, frame-range export (`NOVA_PARITY_AUDIT_2026-12-16.md:70`)
- Urdu/Sindhi localisation — UI strings hardcoded English today (`:71`)
- Asset boards / endless library feed; theme derived from a LUT palette (`:72`)
- Tracking-data JSON export; node-graph branching/merging (`:73-77`)
- 240 fps / 10-bit HDR export claims — current export options honest ceiling (`:78-79`)
- Social-media page / Google sign-up; generic project "Next" (`remaining-requests-audit.md:24,31`)
- Advanced legacy `More` tools ka horizontal migration adhoora (`editor-approved-layout-device-check.md`)
- Har cheez **device-unverified** jab tak phone par exact APK test na ho; green CI saboot nahi

---

## 7. Agla qadam (recommended)

1. `git add -A && git commit && git push` (is clone ki 27 entries).
2. GitHub → Actions → **ApexStudio — APK Build (Transition Fix)** → Run workflow →
   Artifacts → `apexstudio-apk` → `ApexStudio-debug.apk` install karein.
3. Phone par: DISS junction (no black), Fade to Black / Flash to White midpoint
   (design), picker live previews, seek in/out 10×, rotation, rapid apply/remove,
   export vs preview junction frame diff, import→first-preview latency measure,
   Cover/Fit aur enlarged preview visually compare, theme 4 options, wallpaper
   pack, 62 filters, 5 VFX, Upcoming Frames → Preview 3s.
4. `docs/APK_WORKFLOW.md` ke troubleshooting section aur `TRANSITION_FIX_README.md`
   ke 12 manual cases use karein.

**Bottom line:** code toota hua nahi mila; jo mila wo fix kar diya. Ab aapka
"full details" ka jawab ye report hai, aur asli tasalli APK + phone test se aayegi —
usi liye workflow bhi clone mein daal diya hai.
