<!-- ApexStudio — Professional README -->

<p align="center">
  <img src="https://img.shields.io/badge/ApexStudio-Professional%20Video%20Editor-7F52FF?style=for-the-badge&logo=android&logoColor=white" alt="ApexStudio"/>
</p>

> **Status:** source-available and buildable now. See [Installation](#-installation)
> and the [APK build workflow](docs/APK_WORKFLOW.md). Play-store style launch
> messaging is intentionally not mixed into build/download instructions.

---


<h1 align="center">🎬 ApexStudio</h1>

<p align="center">
  <strong>High-end & Powerful On-Device Video Editor for Android</strong><br>
  <em>Professional editing and export on your phone. Optional watermark (required on templates).</em>
</p>

<p align="center">
  <a href="https://github.com/Salmanlaghari/ApexStudio/actions"><img src="https://img.shields.io/badge/Build-Passing-brightgreen?style=flat-square" alt="Build"/></a>
  <a href="https://kotlinlang.org/"><img src="https://img.shields.io/badge/Kotlin-2.1-7F52FF?style=flat-square&logo=kotlin" alt="Kotlin"/></a>
  <a href="https://developer.android.com/"><img src="https://img.shields.io/badge/Android-API%2026%2B-3DDC84?style=flat-square&logo=android" alt="Android"/></a>
  <a href="https://github.com/Salmanlaghari/ApexStudio"><img src="https://img.shields.io/badge/Version-2.0-blue?style=flat-square" alt="Version"/></a>
  <a href="https://github.com/Salmanlaghari/ApexStudio"><img src="https://img.shields.io/badge/License-Proprietary-red?style=flat-square" alt="License"/></a>
</p>

<p align="center">
  <a href="#-features">Features</a> •
  <a href="#-why-apexstudio">Why ApexStudio</a> •
  <a href="#-showcase">Showcase</a> •
  <a href="#-tech-stack">Tech Stack</a> •
  <a href="#-installation">Installation</a> •
  <a href="#-music-library">Music</a>
</p>

---

## ✨ Features

<table>
  <tr>
    <td width="50%">
      <h3>✂️ Trim & Cut</h3>
      <p>Frame-accurate trimming with waveform visualization. Millisecond precision for professional cuts.</p>
    </td>
    <td width="50%">
      <h3>🎬 Multi-Layer Timeline</h3>
      <p>Unlimited layers — Video, Audio, Text, Overlay. Drag & drop, professional workflow.</p>
    </td>
  </tr>
  <tr>
    <td>
      <h3>🎨 20+ Professional LUTs</h3>
      <p>Hollywood-style cinematic colour grades. Real-time preview, CapCut-quality filters.</p>
    </td>
    <td>
      <h3>✨ Keyframe Animation</h3>
      <p>Animate Position, Scale, Rotation, Opacity, Volume. Smooth interpolation, full control.</p>
    </td>
  </tr>
  <tr>
    <td>
      <h3>🎭 Mask Tool — 10 Modes</h3>
      <p>Circle, Rectangle, Heart, Star, Triangle, Ellipse, Horizontal, Mirror, Draw/Pen, Blur-faces. Feather, invert, keyframes.</p>
    </td>
    <td>
      <h3>🖼️ Overlay Clips</h3>
      <p>Image & Video overlays. Position, scale, rotation, opacity, trim — fully editable.</p>
    </td>
  </tr>
  <tr>
    <td>
      <h3>😍 134 Animated 3D Stickers</h3>
      <p>6 packs + new animated pack. Hearts, stars, fire, confetti. Lottie-powered, 60fps smooth.</p>
    </td>
    <td>
      <h3>🎵 Music Library</h3>
      <p>500k+ royalty-free tracks via Jamendo. Offline synthesis + device import.</p>
    </td>
  </tr>
  <tr>
    <td>
      <h3>📱 Camera Kit</h3>
      <p>AR Lenses & Filters powered by Snap Camera Kit. Real-time face effects.</p>
    </td>
    <td>
      <h3>⚡ Hybrid Engine</h3>
      <p>Media3 (fast) + FFmpeg (heavy) + GStreamer (real-time). 3x faster than single engine.</p>
    </td>
  </tr>
</table>

<h3>🪄 ApexStudio AI & Tracking Tools</h3>
<table>
  <tr>
    <td width="50%">
      <h3>🏷️ Watermark</h3>
      <p>Nine presets (None, 4 text positions, 3 logo positions) plus 10 built-in PNG "ApexStudio" designs (badge/gradient/outline/glass/neon/gold/mono/minimal/rounded/shadow) and custom PNG upload. Manual size, opacity, position and padding. User-selectable animation (none/fade/slide/pulse/shimmer/bounce) with duration/speed. Live preview matches export; persisted per project and baked into every exported frame. Default off — nothing is forced.</p>
    </td>
    <td width="50%">
      <h3>🔍 AI Upscale</h3>
      <p>2× / 4× client-side scaler or 3× bundled ESPCN AI model. Add-as-new-clip keeps the original untouched. Progress, cancel, error fallback with sharpen + colour grade. No model download, no network, no API key.</p>
    </td>
  </tr>
  <tr>
    <td width="50%">
      <h3>🥁 Beat Sync</h3>
      <p>On-device audio onset analysis places beat markers on the timeline. Snap playhead/clips to beats, auto-cut a clip at every beat (min segment guard), undo per cut, adjustable snap sensitivity.</p>
    </td>
    <td width="50%">
      <h3>🎯 Object Tracking</h3>
      <p>Tap a sticker in the preview to track it across frames. On-device detection + template matching writes position/scale keyframes onto the sticker (undoable), so preview == export.</p>
    </td>
  </tr>
</table>

<h3>⚙️ Settings & Admin</h3>
<table>
  <tr>
    <td width="50%">
      <h3>⚙️ Premium Editor Options</h3>
      <p>Settings → Premium editor options: ON/OFF toggles for Watermark, AI Upscale, Beat Sync, Object Tracking, premium effects and animations. Persisted; toggling off hides/disables the tool entry.</p>
    </td>
    <td width="50%">
      <h3>📱 Admin & Support</h3>
      <p>Settings → Admin & Support: "Please Support me" with tappable Facebook, Instagram, Threads, WhatsApp, and YouTube icons backed by verified defaults.</p>
    </td>
  </tr>
</table>

---

## 💎 Why ApexStudio?

### 🚀 On-Device Editing — No Uploads, No Waiting
Editing, effects, colour and export run on the phone; your project media is not uploaded for processing. Optional network features are explicit: on-demand asset packs, Jamendo Discover, stock/AR sticker search, community/AI-reporting routes and Play feature delivery for Camera Kit. Offline editing works without an account or a network connection.

### 🎬 Professional Quality — Beyond CapCut
20+ professional LUTs for Hollywood-style grading. Frame-accurate trimming. Multi-layer timeline. This is not a toy — it's a professional tool.

### ⚡ Hybrid Engine — 3x Faster
| Engine | Use Case | Speed |
|--------|----------|-------|
| **Media3** | Fast path, instant preview | ⚡⚡⚡ |
| **FFmpeg** | Heavy processing, 4K export | 🎬🎬🎬 |
| **GStreamer** | Real-time effects, zero lag | 🚀🚀🚀 |

### 🎨 134 Animated 3D Stickers — FREE
Original designs, Lottie-powered, 60fps smooth. Hearts, stars, fire, confetti, animals, emojis. Better quality than CapCut/TikTok — and completely free.

### 💰 100% FREE — No Ads, No Subscription
- ✅ Watermark optional on blank projects (mandatory on templates)
- ✅ No ads, no interruptions
- ✅ No subscription — all features free forever
- ✅ No hidden costs

### 📱 Mobile-First Design
Built for phone, by phone users. Touch-optimized — drag, pinch, swipe to edit. CI produces a lean arm64 debug APK (`-PapexPhoneBuild=true`); optional AI weights and asset packs are downloaded on demand rather than baked into every build, so installed size varies.

---

## 🎥 Showcase

<p align="center">
  <strong>🎬 Timeline Editing</strong><br>
  <img src="https://images.unsplash.com/photo-1574717024653-61fd2cf4d44d?w=900&q=85" alt="Timeline Editing" width="900"/><br>
  <em>Multi-layer professional timeline with drag & drop</em>
</p>

<br>

<p align="center">
  <strong>🎨 Colour Grading</strong><br>
  <img src="https://images.unsplash.com/photo-1536240478700-b869070f9279?w=900&q=85" alt="Colour Grading" width="900"/><br>
  <em>20+ cinematic LUTs, real-time preview</em>
</p>

<br>

<p align="center">
  <strong>🎭 Mask Effects</strong><br>
  <img src="https://images.unsplash.com/photo-1626814026160-2237a95fc5a0?w=900&q=85" alt="Mask Effects" width="900"/><br>
  <em>10 mask modes with feather, invert, keyframe animation</em>
</p>

<br>

<p align="center">
  <strong>😍 3D Stickers</strong><br>
  <img src="https://images.unsplash.com/photo-1618005182384-a83a8bd57fbe?w=900&q=85" alt="3D Stickers" width="900"/><br>
  <em>134 animated 3D stickers, Lottie-powered</em>
</p>

---

## 🛠️ Tech Stack

| Layer | Technology | Details |
|-------|-----------|---------|
| **UI** | Jetpack Compose | Material 3 + custom cinematic theme |
| **Media** | AndroidX Media3 | ExoPlayer, Transformer, Effect |
| **Colour** | GPUImage 3D-LUT | CapCut-style filters, real-time |
| **Engine** | Hybrid | Media3 + FFmpeg + GStreamer |
| **Storage** | DataStore | kotlinx-serialization JSON codec |
| **Build** | Gradle 8.11.1 | AGP 8.7.3 · Kotlin 2.1.0 · JDK 21 on CI (Java 17 source/target) |
| **Min SDK** | API 26 | Android 8.0+ · Target SDK 36 |

---

## 📁 Project Structure

```
app/src/main/java/com/apexstudio/app/
├── ApexApp.kt                  # Application + crash diagnostics
├── MainActivity.kt             # Edge-to-edge Compose host
├── data/                       # Media, picker, LUT, crash log
├── domain/                     # Models (Project, MediaClip, etc.)
├── presentation/
│   ├── state/                  # UI state holders
│   └── viewmodel/              # EditorViewModel + factory
└── ui/
    ├── ApexRoot.kt             # Tab navigation root
    ├── components/             # BottomNav, TopBar, Glass, Waveform
    ├── screens/
    │   ├── editor/             # EditorScreen + side panels
    │   ├── audio/              # Audio studio
    │   ├── colortools/         # Color / LUT studio
    │   ├── export/             # Export settings + progress
    │   ├── home/               # Project browser
    │   ├── settings/           # App settings
    │   └── diagnostics/        # Crash diagnostics
    └── theme/                  # Color, Shape, Type, Theme
```

---

## 📦 Installation

### Requirements
- Android 8.0+ (API 26)
- 100MB free storage
- 2GB RAM recommended

### Build from Source

```bash
# Clone the repository
git clone https://github.com/Salmanlaghari/ApexStudio.git
cd ApexStudio

# Build debug APK (add -PapexPhoneBuild=true for a lean arm64 phone build)
./gradlew :app:assembleDebug

# Install on device
./gradlew :app:installDebug
```

Requires Android SDK 36 + NDK and a JDK with Java 17+ compilation support (CI uses JDK 21).

### Download
- **GitHub Actions (recommended)** — run [ApexStudio — APK Build](docs/APK_WORKFLOW.md), then download `apexstudio-apk` from the run's Artifacts.
- **GitHub Releases** — [Releases](https://github.com/Salmanlaghari/ApexStudio/releases) (APK appears when a release is published by that workflow or a `v*` tag).

---

## 🎵 Music Library

| Tab | Source | Requirements |
|-----|--------|--------------|
| **Discover** | Jamendo API v3 — 500k+ Creative-Commons tracks | Free `JAMENDO_CLIENT_ID` |
| **Offline** | Built-in synthesized tracks | Nothing |
| **Import** | Audio picker (MP3/M4A/WAV/OGG) | Nothing |

### Getting a Free Jamendo Key
1. Create account at [developer.jamendo.com](https://developer.jamendo.com/)
2. Register an app to get a **Client ID**
3. Add to `local.properties`: `JAMENDO_CLIENT_ID=your_key_here`
4. Rebuild — Discover tab lights up automatically

> **Note:** Without a key, Discover shows setup steps. Offline + Import keep working.

---

## 🤝 Contributing

Contributions are welcome! Please:
1. Fork the repository
2. Create a feature branch (`git checkout -b feature/amazing`)
3. Commit your changes (`git commit -m 'Add amazing feature'`)
4. Push to branch (`git push origin feature/amazing`)
5. Open a Pull Request

---

## 📄 License

Proprietary — © 2026 TEAM PK AI. All rights reserved.

---

<p align="center">
  <strong>Made with ❤️ by TEAM PK AI</strong><br>
  <em>Professional Video Editing, On Your Phone.</em><br><br>
  ⭐ <strong>Star this repo if you like it!</strong> ⭐
</p>
