# Premium Edition — Design ka code

Pichhle turns mein maine **sirf PNG** diya tha (HTML/CSS mockup ko render karke).
Ye sahi sawal hai: us design ka **repo mein chalne wala code** abhi tak nahi diya gaya tha.
Ab de rahe hain — **Jetpack Compose (Kotlin)**, `com.apexstudio.app` package,
aur optional HTML/CSS reference jis se wo PNG bani thi.

---

## 1. Files (repo-relative)

| File | Action | Kya hai |
|---|---|---|
| `app/src/main/java/com/apexstudio/app/ui/screens/editor/premium/PremiumTokens.kt` | **NEW** | Colors, aurora gradient, radii, compact-header budget, `Modifier.premiumGlass`, enums |
| `app/src/main/java/com/apexstudio/app/ui/screens/editor/premium/PremiumEditorHeader.kt` | **NEW** | Single-line header + `PremiumViewModeBox` (Fit/Cover/Compare/⛶ **Export ke paas**) |
| `app/src/main/java/com/apexstudio/app/ui/screens/editor/premium/PremiumEditorBody.kt` | **NEW** | Preview (A/B dissolve Canvas), Transport, Timeline (ruler/playhead/3 tracks/DISS/handles), Inspector, Dock |
| `app/src/main/java/com/apexstudio/app/ui/screens/editor/premium/PremiumEditorScreen.kt` | **NEW** | Root shell + `PremiumEditorState` + `@Preview` |
| `docs/PREMIUM_UI_CODE.md` | **NEW** | Ye guide |
| `docs/premium_mockup.html` | **NEW (optional)** | Exact HTML/CSS jinse PNG render hui; design reference only, Android build mein nahi jata |

**Koi existing file replace nahi hoti.** Naya package `...ui.screens.editor.premium` hai,
isliye `EditorScreen.kt`, `EditorTopBar.kt`, `EditorTimelineUi.kt`, theme files aur
transition fix ki 11 files bilkul untouched rehti hain.

---

## 2. Design decisions jo code mein hain

- **Compact header:** `HeaderPadding = 9dp vertical`, back 30dp, brand 16sp,
  `1080P · 30` outlined capsule, `Export` gradient capsule, Saved dot — sab ek `Row`.
- **View modes** alag row nahi: `PremiumViewModeBox` (28dp high) `Spacer(weight=1f)` ke baad,
  `1080P`/`Export` se pehle. Fullscreen icon-only (`Icons.Rounded.Fullscreen`).
- Jo ~70px bacha wo preview ko gaya (`height(330.dp)`).
- `Modifier.premiumGlass` = clip → glass fill → **1px aurora gradient border**.
  Header, transport, timeline, dock sab isi se bane (ek hi visual language).
- Tokens `ApexPalette` / `ApexThemeTokens` se derive hote hain; sirf ek naya hue
  `Magenta #FF4DCE` aurora ka teesra stop hai.
- **Preview = Export:** `drawDissolveScene(progress)` A (sunset mountains) aur
  B (teal city) ko Canvas par draw karta hai + beech translucent blend band.
  **Koi black band nahi** — yahi transition fix ka visible proof hai.
  `progress` parameter compositor ke `progressAt()` se bind karne ke liye rakha hai.
- Timeline Canvas: ruler ticks, 3 lanes, 4 gradient clips, selected clip aurora stroke +
  trim handles, keyframe diamonds, deterministic waveform (`barHeight`), `0.25s / 0.25s`
  handle micro-bars, `DREAM BIG` / `STICKER` segments, zoom buttons,
  cyan→white→violet playhead, aur **DISS diamond** bilkul usi junction par.
- `PremiumTransitionInspector`: "A/B blend · handles 0.25s + 0.25s · Fade to Black /
  Flash to White are the only solid midpoints".
- Dock `horizontalScroll(rememberScrollState())` — README ke "primary dock is
  horizontally scrollable" ke mutabiq. View mode / dock selection **real state** hai
  (`mutableStateOf`), tap par switch hota hai; koi dead static button nahi.

---

## 3. Kaise dekhein (2 minute)

**Android Studio:** `PremiumEditorScreen.kt` kholo → **Split / Design** →
`@Preview(showBackground = true, widthDp = 411, heightDp = 891)`.
Ya `ApexTheme(option = ApexThemeOption.NEON) { PremiumEditorScreen() }` kahin se call karo.

**Build:** koi naya dependency nahi. `material-icons-extended`, `material3`,
`ui-tooling-preview` pehle se `libs.versions.toml` (Compose BOM `2024.12.01`) mein hain.
`./gradlew :app:compileDebugKotlin` clean hona chahiye.

---

## 4. Asli app se jod diya gaya (19 Dec 2026) — AB APPLIED

Pehle ye 3 edits "optional / baqi" the. Ab **kar diye gaye**, lekin poora shell
replace karke nahi — **sirf chrome swap** kiya gaya, taake player/timeline/fix
kabhi na toote. Poora detail: `docs/PREMIUM_CHROME_WIRING.md`.

1. **Opt-in flag:** `SettingsPreferences.premiumChrome()` (DataStore key
   `editor_premium_chrome`, default `false`) + Settings → **"Premium editor layout"**
   toggle. Band rehne par bilkul purana layout.
2. **Real actions bridge:** `premium/PremiumEditorChrome.kt` (NEW) —
   `PremiumChromeState` live `EditorState`/`projectTransitionPlan`/watchdog flags se,
   aur `PremiumChromeActions` ke har lambda wahi `EditorViewModel` route call karte
   hain jo `TopAppBarSection` / `EditorTransportSection` / `EditorBottomToolbarSection`
   pehle se use karte the. Koi placeholder callback nahi.
3. **3 swap points in `EditorScreen.kt`:** header, transport, bottom dock —
   `if (premiumChrome) Premium…Chrome(...) else` purana composable.
   `EditorPreviewSection`, `VideoTimeline`, panels aur transition watchdog
   **kabhi replace nahi hote**; isliye transition + hang fix intact hai.

Jo **abhi bhi shell-only** hai: `PremiumEditorScreen.kt` ka Canvas-painted preview
aur `PremiumTimeline` Canvas design reference hain. Wired chrome unhe call nahi
karta — asli decoded frames hamesha `EditorPreviewArea` ke player surface se aate
hain. Yani design ka look mila, aur asli engine bhi waisa hi chalta hai.

> **Zaroori:** transition fix wali files (`PackedFrameGuard.kt`,
> `PackedTransitionGlEffect.kt`, `uLastFrame`, `frameAtSafe`, ...) se iska koi
> lena-dena nahi. Ye sirf UI shell hai. Fix ke bina bhi ye shell dikhega, lekin
> junction par asli A/B pixels player se aayenge — isliye dono ko saath rakho.

---

## 5. Limitations (seedhi baat)

- Ye **UI shell** hai, poora editor rewrite nahi. Real project state, Media3 player,
  GL surface, thumbnail decoder aur gesture handling existing `EditorScreen.kt` ke hain.
- Preview ka scene Canvas-painted hai (design reference), decoded video frame nahi.
  APK chalane par `PremiumPreviewArea` ki jagah `EditorPreviewArea` ka player surface
  aayega — tabhi asli dissolve dikhega.
- `Icons.Rounded.*` material-icons-extended se hain. Agar koi icon resolve na ho
  (BOM upgrade), `dockIcon()` / `PremiumIconButton` me sirf wo ek name badlo.
- `Spacer(50.dp)` status-bar inset hai; production mein host ke `WindowInsets`
  (existing edge-to-edge setup) use karo.
- `docs/premium_mockup.html` **reference** hai — Chrome me khol kar exact PNG
  dobara dekhi ja sakti hai. Isse Android build mein include mat karo.

---

## 6. Deliverables ka rishta

| Turn | Mila |
|---|---|
| Pehle | PNG visuals (HTML/CSS se rendered) |
| Fix turns | `ApexStudio_Complete_Fix.zip` (11 `.kt` + JSON + README) |
| Workflow turn | `ApexStudio_GitHub_Workflow.zip` (`.yml` + `.md`) |
| Design-code turn | Design ka asli Compose code (4 `.kt`) + guide + HTML reference |
| Audit turns | `ApexStudio_Audit_FixPack.zip` (bug fixes, 16 tests, workflow, reports) |
| **Wiring turn (abhi)** | `PremiumEditorChrome.kt`, Settings flag + toggle, `EditorScreen.kt` ke 3 swaps, `PremiumChromeRoutingTest.kt`, `docs/PREMIUM_CHROME_WIRING.md` |

Sirf `.kt` / `.md` / `.html` / `.json` / `.yml` — koi script ya executable nahi.
