# ApexStudio — Play Console closed testing pack

Prepared 15 Dec 2026. Final submit is always Prince's tap.

## Identity

- App title (28/30 chars): **ApexStudio - Power Your Hand**
- Package: `com.apexstudio.app`
- Version: 1.0.0 (versionCode 1)
- Category: Video Players & Editors
- Contact email: laghariprince2@gmail.com
- Privacy policy: https://salmanlaghari.github.io/apexstudio/privacy/
- Account deletion (web): https://salmanlaghari.github.io/apexstudio/delete-account/
- Account deletion (in app): Settings → Delete account

## Assets in this folder

- `icon-512.png` — 512×512 PNG, Play store icon (Prince-approved design,
  full-square, no white border).
- `feature-graphic-1024x500.png` — feature graphic.
- Phone screenshots still needed: at least 2, better 5, clean captures
  (Home, multi-layer timeline, Filters/Laghari Pack, Text/banner,
  Colour/HSL or Export). No personal media, no status-bar notifications,
  no bug-report screenshots, no mockups.

## Short description (70/80)

Edit video on your phone: timeline, filters, text, effects and export.

## Full description

ApexStudio is a video editor that puts a full editing timeline in your hand. Build a project from your own clips and photos, arrange it layer by layer, shape the colour, add text and effects, and export at the quality you choose.

**Timeline editing**
Trim and split clips on a multi-layer timeline with video, audio, text, sticker and overlay tracks. Reorder layers, set each item's timing, and use keyframes to animate position, scale, rotation and opacity over time.

**Colour and filters**
Apply one-tap filter looks, including the Laghari Pack, and control their strength yourself. Adjust brightness, contrast, saturation, exposure and temperature, grade a selected area of the frame with HSL area controls, build your own look with the manual filter maker, or import .cube LUT files.

**Text, banners and overlays**
Add text with styles, colours and animation, place it inside banners, and move it exactly where you want it. Add photo and video overlays, stickers, masks with adjustable shape and feather, transitions between clips, and draw directly on your video.

**Templates, stock and Community**
Start from slideshow and video templates, browse free stock photos and videos inside the app, and explore Community presets shared by other creators — download and apply a preset, or share your own. Community items can be reported from inside the app.

**Export your way**
Choose your export resolution and frame rate before rendering, so the final file matches where you plan to share it.

Editing happens on your device. An internet connection is needed for stock media and Community features, and Community sharing requires sign-in.

ApexStudio is currently in closed testing. Tester feedback on editing, preview and export quality will shape the public release.

(Remove the last paragraph for public release.)

## Release notes — closed testing 1.0.0

Welcome to the first closed test of ApexStudio 1.0.0.

Try the multi-layer timeline, filters and Laghari Pack looks, text and banners, transitions, masks, keyframes, stock media, Community presets and export settings.

Please tell us your phone model, what you were editing, and what happened if anything crashes, looks wrong, or exports differently from the preview. Your feedback will shape the public release.

## Console declarations (recommended answers — verify against shipped build)

- Ads: **No ads** (no ad SDK in the app).
- In-app purchases: **None**.
- App access: editor works without sign-in; Google sign-in only for
  Community actions (download/like/upload/report/block). Reviewers can
  use the full editor without an account; note this in App access.
- Content rating: user-generated content = **Yes** (Community presets,
  moderated before public, report + block in app); no violence/sexual
  content in the app itself; users can interact/share content online.
- Target audience: adults/general (not directed at children; do not
  select under-13 age groups).
- Data safety (draft — confirm in Console):
  - Collected: email address + name (Google sign-in, account management),
    user IDs, user-generated content (Community preset uploads, reports).
  - Shared: none sold/shared for advertising; data processed by Google
    Firebase as service provider.
  - Encrypted in transit: Yes (HTTPS).
  - Deletion: Yes — in-app Settings → Delete account + web request page.
  - Media/photos/videos: processed on device, not collected.
  - Camera/microphone: used only for user-chosen camera/AR/recording
    features, not collected.
- Permissions: INTERNET, CAMERA (AR/camera capture), RECORD_AUDIO
  (voice/recording features), MODIFY_AUDIO_SETTINGS, POST_NOTIFICATIONS.
  No broad storage, location, SMS or contacts permission.
- Closed testing: create track, add tester email list (12 testers for
  the new-developer production-access requirement), upload signed AAB
  as draft, Prince reviews and taps submit/rollout himself.

## Before submit checklist

1. App created in Play Console with title above (API cannot create apps;
   package was not found via Play API on 15 Dec 2026 — 404).
2. Store listing filled (icon, feature graphic, screenshots, texts).
3. Privacy policy URL + data safety + content rating + target audience
   + ads + app access declarations completed.
4. Firestore rules republished (account-deletion report delete rule).
5. Firebase Android app SHA-1/SHA-256 for the upload key (and later the
   Play app-signing key) added so Google sign-in works in Play builds.
6. Signed AAB uploaded to closed testing as draft; Prince submits.
