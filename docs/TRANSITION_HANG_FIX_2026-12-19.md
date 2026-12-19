Pack fix branch was written against an older base (~#528); I have adapted it onto main 51385e3 (#531).
Preserved from main: #530 TransitionStallTracker rate-based stall detection, #525/#526 texture-0 and
solid-midpoint guards, #527 workflow resolve-build-type and add-mask steps, #528 Premium aurora,
and #531 previewTier downscale. Only the new fixes were applied: retry latch, one bounded forward-nudge
reseek with 900ms grace and source reveal, 1.2s stall threshold, ES2-safe retainOutputFrame, and the
XML test-count check. Device-unverified until Prince tests on a physical phone.

---

# Transition hang + black — regression fix (19 Dec 2026)

Report: "transition add karte hi screen black, aur video hung ho jati hai, smoothly play honi chahiye".
Ye **naya bug** tha, pehle wale black-screen fix ke baad. Usi applied code ko
line-by-line parh kar root cause nikala — koi naya architecture nahi, khud
hamari recovery policy hang bana rahi thi.

---

## 1. Asli root cause (3 chain reactions)

### A. `seekTo(positionMs)` — same-position seek (hang ka seed)
`EditorScreen.kt` watchdog ka RESEEK branch `player.seekTo(positionMs)` karta
tha, yani **usi position** par seek jahan player phasa tha. Media3 isko no-op
(or decoder flush without new input registration) treat karta hai, isliye
`MultipleInputVideoGraph` ka "har registered input ka queued frame aaye" wala
starvation theek hi nahi hua. Multi-input GL player ruka raha.

### B. `lastAdvanceAtMs = nowMs` — freeze ko baar baar refresh karna
Har RESEEK ke baad watchdog ne apna stall-clock reset kar diya. Iska matlab:
2.5s freeze → seek(no-op) → naye 2.5s freeze → ... 3 attempts. Uppar se
`thresholdMs = 2_500L`. Total ~7.5s sirf ek cycle mein.

### C. Timed auto-retry loop — hang amplifier
`LaunchedEffect(transitionPreviewFailed, transitionPreviewEligible)` 4s baad
`transitionPreviewFailed = false` kar deta tha → build effect naya
`CompositionPlayer` + naya GL composition banata → wahi stall → failover →
4s → phir. `transitionPreviewRetryCount < 3` hone se **3 poori cycles**,
~35s tak black/hung, har cycle mein naye decoder/GL resources.

### D. Kyun BLACK bhi tha (sirf hang nahi)
`EditorPreviewArea.kt:594,667`: `showTransition = transitionPlayer != null &&
transitionPlayerVisible`; ready hote hi source `TextureView` ka `alpha = 0f`
ho jata hai aur neeche wala `SurfaceView` (CompositionPlayer) dikhta hai.
Jab wo player stall hota hai, source chhupa rehta hai aur upar wali surface
frozen/black frame par atki rehti hai. Isliye "kuch second black phir theek"
aur "video hung" ek hi mechanism ke do chehre the.

### E. GL retention bhi jank de raha tha
`PackedTransitionGlEffect.retainOutputFrame()` GLES3-only
`GL_READ_FRAMEBUFFER_BINDING` / `GL_DRAW_FRAMEBUFFER_BINDING` use karta tha.
Media3 ka frame processor ES2 context par bhi chal sakta hai — wahan ye enums
invalid hain, copy fail hoti thi, **har frame** GL error raise hota tha
(error flood → jank), aur `lastFrameTexture` neutral grey par reh jata tha
(real last picture ki jagah).

> **Player clock theek tha.** Masla renderer surface ke reveal/failover
> state aur recovery policy ka tha, clock ka nahi.

---

## 2. Fix (4 files + tests + workflow)

| File | Change |
|---|---|
| `data/export/TransitionPreviewHelpers.kt` | Stall threshold `2500 → 1200ms`; `maxReseeks 2 → 1`; naye pure helpers: `transitionReseekTargetMs` (forward nudge 250ms), `transitionRecoverySucceeded` (≥100ms advance), `transitionRecoveryExpired` (900ms grace), `transitionRetryBudgetExhausted`; consts `TRANSITION_*` |
| `ui/screens/editor/EditorScreen.kt` | Watchdog rewrite: keys ab `(transitionPreviewPlayer, state.isPlaying)`; `watchdogReady` via `rememberUpdatedState`; **stall par pehle `transitionPreviewReady = false`** (source surface foran reveal + `resumeEditorPreview` se playback chalti rahe), phir EK real forward seek; 900ms grace mein advance ho to dissolve wapas, warna **latched** failover. Timed auto-retry loop hata diya; `LaunchedEffect(transitionPreviewFailed)` retry budget latch karta hai; build guard `transitionRetryBudgetExhausted` use karta hai |
| `data/gl/PackedTransitionGlEffect.kt` | `retainOutputFrame()` ab koi framebuffer binding nahi cherta (GLES20 calls, ES2/ES3 dono par safe); `GL_ACTIVE_TEXTURE` save/restore; ek `glGetError()` drain → per-frame error flood band; fail par neutral frame + `Log.w` |
| `app/src/test/.../TransitionBlackFixTest.kt` | 10 → **16** tests (6 naye: real forward seek, bounded grace, real clock advance, short stall detection, latched retry budget, ES2-safe retention) |
| `.github/workflows/apk-build.yml` | Test-count check `grep tests="10"` → XML parse (`>=10`, `failures=0`, `errors=0`) taake naye tests CI ko na todein |

**Koi naya file nahi, koi script/executable nahi, koi architecture change nahi.**
Pehle wala `PackedFrameGuard` / `uLastFrame` / shader / contract fix **waisa hi**
hai — Fade to Black / Flash to White ka solid midpoint ab bhi design hai.

---

## 3. Naya behavior (kya expected hai)

1. Transition lagao → preview dissolve dikhata hai (jahan device support kare).
2. Agar multi-input graph junction par starve ho:
   - **1.2s** ke andar source `TextureView` reveal → video **hard-cut** se chalti
     rahegi, rukti nahi, black nahi.
   - Saath hi ek **real** `seekTo(position + 250ms)` aur **900ms** grace.
   - Clock aage badha → transition surface wapas reveal, dissolve continue.
   - Nahi badha → latched failover, ek dafa message:
     "The transition couldn't play in preview. It will still be in your exported video."
3. Dobara build/stall/rebuild loop **nahi**. Retry sirf explicit: transition
   badlo / dobara Apply karo (`transitionSignature` effect) ya editor reopen.
4. Preview aur export ab bhi ek hi `Plan` / `progressAt` / shader use karte
   hain; export mein transition hamesha render hota hai.

---

## 4. Test cases

**JVM (`./gradlew :app:testDebugUnitTest` → `TransitionBlackFixTest`, 16):**
existing 10 + `reseek target is a real forward seek not the same position`,
`recovery is bounded by a short grace not another full stall threshold`,
`recovery only succeeds on real clock advance`,
`stall detection is short enough to keep playback smooth`,
`failover latches the retry budget so the rebuild loop cannot repeat`,
`gl retention uses es2-compatible calls and drains errors`.

**Device (APK install ke baad):**
1. DISS lagao, play karo → junction par black na ho, video na ruke.
2. Junction ke andar 10× seek in/out → har baar ≥1 frame advance, koi latch loop na ho.
3. Stall simulate karne ke liye lambe source / kam RAM wala device → 1.2s mein
   source surface aaye, hard-cut playback continue, message ek hi dafa aaye.
4. 4s, 10s, 40s tak play → koi rebuild cycles / growing memory na ho
   (`logcat -s EditorScreen` mein "revealing source" ek se zyada na aaye).
5. Rapid apply/remove transition 10× → stale `transitionPreviewPlayer` na bache.
6. Fade to Black / Flash to White midpoint → solid black/white (design), baqi
   transitions mein kabhi solid band na ho.
7. Picker preview aur timeline preview dono same frame dikhayein.
8. Export karke junction frame compare karo → preview=export parity.
9. `logcat` mein `Last-frame retention copy failed` na aaye (ES2 path bhi).
10. Rotation / background-foreground / low-end SoC par repeat 1–4.

---

## 5. Honest limits

- Yahan Gradle compile / device run nahi hua (Gradle 8.11.1 zip 403, no Android
  SDK, JDK 11, 437MB disk). 48 Python regressions OK, 13 model pins OK,
  YAML valid, brace/paren balance 0, symbols resolve — lekin **phone par
  smoothness ka saboot APK se aayega**.
- Agar device ka multi-input graph hi support na kare, preview hard-cut
  dikhaega; transition **export mein** phir bhi rahega. Ye fallback design hai,
  failure nahi.
- `glCopyTexSubImage2D` wala retained frame ab bhi GPU copy par depend karta
  hai; jis driver par copy unsupported ho, neutral grey + `Log.w` aayega —
  black kabhi nahi.

---

## 6. Agla qadam

`git add -A && git commit && git push` → Actions →
**ApexStudio — APK Build (Transition Fix)** → `apexstudio-apk` → install →
upar ke 10 device cases. `docs/APK_WORKFLOW.md` mein troubleshooting hai.
