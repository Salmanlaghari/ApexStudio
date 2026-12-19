# Premium chrome → real EditorScreen wiring (19 Dec 2026)

User: *"premium shell ko asli se jod do"*. Ye uska applied jawab hai.
**Approach:** poora editor rewrite NAHI — sirf chrome (header / transport / dock)
swap kiya gaya, real preview player, `VideoTimeline`, panels, Media3/export aur
transition + hang fix bilkul untouched. Isliye koi regression nahi aata.

---

## 1. File mapping (repo-relative)

| File | Action | Kya |
|---|---|---|
| `app/src/main/java/com/apexstudio/app/ui/screens/editor/premium/PremiumEditorChrome.kt` | **NEW** | `PremiumChromeState`, `PremiumChromeActions`, pure routing (`premiumDockAction`, `premiumViewIntent`, `premiumTransitionStatus`), 4 composables: Header / Transport / Dock / Status |
| `.../premium/PremiumEditorHeader.kt` | **REPLACE** | `resolutionOptions` + `onSelectResolution` params; static `1080P · 30` chip ab working `DropdownMenu` (720P/1080P/1440P/4K) |
| `.../premium/PremiumEditorBody.kt` | **REPLACE** | `PremiumTransport` ab `isPlaying` / `canUndo` / `canRedo` leta hai; Play↔Pause icon, Undo/Redo enablement, `PremiumIconButton(enabled)` |
| `.../premium/PremiumTokens.kt` | unchanged (pack mein include) | Colors / aurora / `premiumGlass` / enums |
| `.../premium/PremiumEditorScreen.kt` | unchanged (pack mein include) | Standalone `@Preview` shell; wired chrome isse call nahi karta |
| `.../settings/SettingsPreferences.kt` | **REPLACE** | `editor_premium_chrome` boolean key, `premiumChrome(): Flow<Boolean>` (default `false`), `setPremiumChrome()` |
| `.../settings/SettingsScreen.kt` | **REPLACE** | `premiumChrome` collect + **"Premium editor layout"** `VideoToggleRow` (`settings-premium-chrome` testTag) |
| `.../editor/EditorScreen.kt` | **REPLACE** | `premiumChrome` collect; `PremiumChromeActions`/`PremiumChromeState` bridge; 3 `if (premiumChrome)` swap points |
| `app/src/test/java/com/apexstudio/app/ui/screens/editor/premium/PremiumChromeRoutingTest.kt` | **NEW** | 5 JVM tests |
| `docs/PREMIUM_UI_CODE.md` | **REPLACE** | §4 ab "AB APPLIED", §6 deliverables table update |

Root par unzip karo → paths exact repo structure mein hain. Koi script/executable nahi.

---

## 2. Har control ka asli route (koi dead button nahi)

| Premium control | Real action |
|---|---|
| Back | `entryWorkspace == "edit" → onBack()` else `onCloseWorkspace()` |
| Export | `isColorWorkspace → colorExportRequest++` else `onExport()` |
| `1080P · fps` chip | `vm.setSelectedResolution()` (real dropdown) |
| Fit / Cover | `vm.setVideoFitMode(clip.id, FIT/COVER)` ya photo ke liye `toggleCoverFitMode` |
| Compare | `vm.toggleGpuFilterCompareMode()` |
| Fullscreen (box + transport) | `vm.toggleFullscreenPreview()` |
| Play / Pause | `vm.togglePlay()` |
| ±1 frame | `vm.stepFrame(forward)` |
| Undo / Redo | `vm.undo()` / `vm.redo()` |
| Keyframe | `vm.openKeyframeAnimationPanel()` |
| Dock: Media | `showAddMediaMenu` + `EditorPanelKey.ADD_MEDIA_MENU` |
| Dock: Audio | `importPhoneMusic()` |
| Dock: Text | `vm.openTextHub()` |
| Dock: Overlay | pending-overlay flags + system `PickVisualMedia` ( Toast guard ke saath ) |
| Dock: Stickers | `vm.openStickerPanel()` |
| Dock: FX | `vm.openFxPanel()` + `EditorPanelKey.FX` |
| Dock: Filters | `workspaceIsFilters` + `openEffectsWorkspace(false)` |
| Dock: More | `vm.openAdvancedSettings()` |

Timecode `TimeFormat.msToTimecode(state.playerPositionMs, includeFrames = true, fps = project.fps ?: 60)`.
Saved dot `state.projectSaveStatus == ProjectSaveStatus.SAVED`.

---

## 3. Status chips sach bolte hain

`premiumTransitionStatus(transitionCount, eligible, ready, failed)`:

| State | Chip |
|---|---|
| 0 transitions | kuch nahi |
| eligible && ready | `Preview = Export · No black frames` |
| eligible, abhi ready nahi | `Transition preview preparing…` |
| failed / not eligible | `Preview fallback · transition still exports` |

Saath mein `N transition(s)` counter. Ye design PNG ka static text nahi —
`projectTransitionPlan` aur watchdog flags se roz update hota hai.

---

## 4. Safety invariants

- Premium **default OFF** (`preferences[premiumChromeKey] ?: false`) → kisi bhi
  existing user ka layout nahi badalta.
- `EditorPreviewSection(...)`, `VideoTimeline`, `EditorTransportSection`,
  `EditorBottomToolbarSection`, `transitionPlaybackStalled(...)` sab file mein
  maujood aur classic branch mein active.
- `PremiumEditorScreen(` kabhi `EditorScreen.kt` se call nahi hota — Canvas wala
  mock preview engine ban kar nahi baithta.
- Transition fix (`PackedFrameGuard`, `uLastFrame`, bounded recovery, 16 tests)
  aur uski watchdog is wiring se zero overlap rakhte hain.

---

## 5. Tests

`./gradlew :app:testDebugUnitTest` → 21 tests (16 `TransitionBlackFixTest` +
5 `PremiumChromeRoutingTest`):
1. har 8 dock tool → real action mapping
2. har 4 view mode → real intent
3. status sirf ready par parity/no-black claim kare; fallback "still exports" bole
4. Settings preference opt-in + sahi DataStore key
5. `EditorScreen.kt` chrome swap kare par real preview/watchdog replace na kare

**Device (APK aane par):**
1. Settings → Premium editor layout OFF → purani screenshot wali screen exactly.
2. Toggle ON → editor reopen → compact aurora header, viewbox Export ke paas,
   glass transport, compact dock, status chip.
3. `1080P` chip → 4K chuno → asli resolution state badle.
4. Fit ↔ Cover ↔ Compare ↔ ⛶ → framing/compare/fullscreen sach mein badle.
5. Play, ±1 frame, Undo/Redo, Keyframe → asli playback/panel.
6. Dock ke 8/8 buttons → apna asli panel/picker khole (koi Toast-dead end na ho).
7. DISS lagao → junction par black/hang na ho; chip `Preview = Export · No black frames`.
8. Low-end device par fallback → chip `Preview fallback · transition still exports`,
   video hard-cut se chalti rahe.
9. Toggle OFF wapas → classic chrome, koi state leak na ho.
10. Rotation / background-foreground / rapid toggle 10× → koi stale player na bache.

---

## 6. Jo abhi baqi hai (seedhi baat)

- **Gradle compile / device run yahan nahi hua** (Gradle 8.11.1 zip 403, no Android
  SDK, JDK 11, 437MB). Static checks: 48 Python regressions OK, YAML/JSON valid,
  brace/paren balance 0, tamam `EditorViewModel` methods aur `EditorState` fields
  verify, saare premium API callers update. Asli saboot APK se aayega.
- Workflow ka **11-guard step** abhi premium wiring ko check nahi karta (test-count
  step XML parse karta hai, `>=10` — 21 tests usse pass honge). Chahein to agle
  turn 2 guards add kar doon: `PremiumEditorChrome.kt` + `settings-premium-chrome`.
- `PremiumEditorScreen.kt` / `PremiumTimeline` Canvas ab bhi design reference hain;
  inhe deliberately wired nahi kiya, kyunki asli thumbnails/waveform/gestures
  `VideoTimeline.kt` deta hai.

`git add -A && git commit && git push` → Actions → `apexstudio-apk` → upar ke
10 device cases.

> CI note (19 Dec 2026): installable-APK + VFR jobs on 147ea4d5 failed on infra (Gradle cache service 400, junit:junit:4.13.2 resolution) while Release/GLES/Kilo passed on the same head and VFR passed on the previous head. This docs commit retriggers CI once.
