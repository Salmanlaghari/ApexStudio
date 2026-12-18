# APK via GitHub Actions — ApexStudio (Transition Fix)

Ye workflow **sirf ek kaam** karta hai: fix wala installable APK banakar
Actions artifact (aur optionally GitHub Release) mein daal deta hai. Local
sandbox mein jo build block tha (Android SDK, JDK 17/21, Gradle 8.11.1 ka 403,
437 MB disk, NDK/GStreamer toolchain), GitHub runner par wo sab maujood hai.

> Repo mein pehle se `.github/workflows/android-build.yml` hai jo full CI
> (emulator regression, host GLES, AAB, bundletool size report) chalata hai.
> Usko **badla nahi gaya**. Ye naya `apk-build.yml` uska chhota, tez
> "APK-only" raasta hai — aur README ke "GitHub Releases — Latest APK" link ko
> kaam karne layak banata hai.

---

## 1. Ek dafa ka setup (3 commands)

```bash
git clone https://github.com/Salmanlaghari/ApexStudio.git
cd ApexStudio

# (a) poora fix repo root par
unzip /path/to/ApexStudio_Complete_Fix.zip

# (b) workflow file add karo
unzip /path/to/ApexStudio_GitHub_Workflow.zip

git add -A
git commit -m "Transition black-screen fix + APK workflow"
git push origin main
```

`ApexStudio_GitHub_Workflow.zip` root par unzip hota hai, isliye file yahan jati hai:

| File | Repo path |
|---|---|
| `apk-build.yml` | `.github/workflows/apk-build.yml` |
| `APK_WORKFLOW.md` | `docs/APK_WORKFLOW.md` |

Sirf `.yml` + `.md`. Koi script/executable nahi.

---

## 2. APK lene ka sabse tez raasta

**GitHub → Actions → "ApexStudio — APK Build (Transition Fix)" → Run workflow**
- Branch: `main`
- `build_type`: **debug** (recommended)
- `publish_release`: `false` (sirf artifact chahiye) ya `true` (Release bhi chahiye)

Run khud bhi chal jata hai agar:
- `apk/**` branch par push karo, ya
- `v*` tag push karo (tag par **Release automatically** ban jati hai), ya
- `main` par PR kholo (sirf test + build, Release nahi).

**Download:** run ke page ke neeche **Artifacts → `apexstudio-apk`**
→ `ApexStudio-debug.apk` + `SHA256SUMS.txt`.

Cold run ≈ 20–40 min, cached ≈ 8–15 min (`docs/CI_BUILD_GUIDE.md` ke mutabiq).
Artifact 30 din, JUnit results 14 din.

**Install:** debug APK seedha phone par `adb install -r ApexStudio-debug.apk`.
`debug.keystore` repo mein committed hai aur stable debug identity deta hai,
isliye purane debug build ke upar install hone par signature conflict nahi hoga.

---

## 3. Workflow kya verify karta hai (sirf compile nahi)

1. **Fix presence guard** — 11 jagah grep se check (`PackedFrameGuard.kt`,
   `glCopyTexSubImage2D`, `uLastFrame`, `frameAtSafe`, `transitionStallRecovery`,
   `setMediaItem(item, startPositionMs)`, `TransitionBlackFixTest.kt`). Agar kisi
   ne sirf workflow push kiya aur fix zip apply nahi ki, to run **fail** ho jata
   hai with clear message — green APK from unfixed code nahi milega.
2. `:app:testDebugUnitTest` — poori JVM suite.
3. `TransitionBlackFixTest.xml` mein `tests="10"`, `failures="0"`, `errors="0"`.
4. `zipalign -c -P 16 4` (16 KB page alignment).
5. `apksigner verify --print-certs` (signed APK).
6. `sha256sum` → `SHA256SUMS.txt` aur Step Summary mein commit, size, hash.

Build command (repo ke proven CI se liya):
`./gradlew :app:assembleDebug -PapexPhoneBuild=true --stacktrace --no-daemon`

Setup bhi `android-build.yml` se hi copy hai: JDK 21 (Temurin), Gradle 8.11.1,
SDK `platforms;android-36 build-tools;36.0.0 cmdline-tools;latest ndk;28.2.13676358 cmake;3.22.1`,
licenses, `chmod +x gradlew`, debug keystore safety net.

---

## 4. Release chahiye to

`publish_release: true` (aur `release_tag` khali chhod do) →
tag `v1.0.2-fix-<run_number>` ban kar **Releases → Latest APK** par APK attach
ho jata hai. Ya manually:

```bash
git tag v1.0.2-transition-fix
git push origin v1.0.2-transition-fix
```

Tag push par workflow khud chal kar `softprops/action-gh-release@v2` se APK
attach kar deta hai. Isse README ka "Download — GitHub Releases — Latest APK"
waqai kaam karna shuru kar deta hai.

> `permissions: contents: write` isi Release step ke liye hai. Baqi sab
> read-only hai. Secrets optional hain.

---

## 5. Secrets (optional)

| Secret | Kya karta hai | Na ho to |
|---|---|---|
| `SNAP_CAMERA_KIT_TOKEN` | `BuildConfig.SNAP_CAMERA_KIT_TOKEN` | app setup message dikhata hai |
| `JAMENDO_CLIENT_ID` | `BuildConfig.JAMENDO_CLIENT_ID` (Discover music) | offline tracks + device import chalte hain |

Fork PR par ye blank rahenge — build phir bhi chalega.

---

## 6. Inputs

| Input | Default | Matalab |
|---|---|---|
| `build_type` | `debug` | `release` par ephemeral throwaway keystore banati hai |
| `publish_release` | `false` | APK ko GitHub Release par attach kare |
| `release_tag` | `''` | khali → `v1.0.2-fix-<run_number>` |

**Release APK note:** har run par nayi throwaway key banti hai, isliye release
APK purane release install ke upar **nahi** lagegi (signature conflict). Device
testing ke liye hamesha debug APK use karein.

---

## 7. Troubleshooting

| Run ka error | Hal |
|---|---|
| "Transition fix is not in this checkout" | `ApexStudio_Complete_Fix.zip` repo root par unzip karke commit/push karo |
| `TransitionBlackFixTest.xml not found` | unit test task fail hua → `gradle-test.log` artifact / error digest dekho |
| `zipalign -c -P 16 4` fail | NDK/AGP version mismatch; `ndk;28.2.13676358` pin check karo |
| `apksigner verify` fail | `debug.keystore` missing/corrupt; workflow khud generate kar leta hai |
| Release step 403 | repo Settings → Actions → General → Workflow permissions = **Read and write** |
| Local `gradle-8.11.1-bin.zip` 403 | runner par nahi hota; local machine par proxy/network theek karein |
| Installation signature conflict | `adb install -r` use karo; blindly uninstall mat karo (projects save hain) |

---

## 8. Ye abhi bhi design concept hai

Workflow sirf **APK** deta hai. Premium UI visuals (`ApexStudio_Premium_Compact_*.png`)
code-based design concept hain, device screenshot nahi. APK install karke
editor kholne par hi asli screen dikhegi — tab un visuals se compare karna
aur DISS junction par "No black frames" verify karna hota hai
(`docs/APK_WORKFLOW.md` ke Manual test cases `TRANSITION_FIX_README.md` mein hain).
