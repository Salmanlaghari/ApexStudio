# ApexStudio Community — Firebase backend (LIVE, free Spark plan)

Set up 11 Dec 2026 under Prince's account:

- Project: `apexstudio-91b12` (number 1041369961370), Spark (free) plan
- Android app `com.apexstudio.app`, `app/google-services.json` committed
  (publishable config, not a secret)
- Firestore (production mode, asia-south1) + Authentication with the
  **Anonymous** provider enabled
- Cloud Storage is NOT used (it needs the paid Blaze plan). Presets are
  small JSON, stored in Firestore documents with a 256 KB cap.
  Thumbnails can move to Storage later if Prince upgrades.

## One remaining console step: publish the security rules

Firestore production mode starts locked (deny all). Until the rules are
published, the app cannot read/write community data.

1. Firebase console → project `apexstudio-91b12` → **Firestore
   Database → Rules** tab.
2. Delete what's there, paste the entire contents of
   [`firestore.rules`](../firestore.rules) from the repo root.
3. **Publish.**

## How it works

- Browse is public view-only (APPROVED items readable without
  sign-in); using Community (download/like/upload/report/block)
  requires Google sign-in. Anonymous auth is rejected.
- Uploads are created `PENDING` (rules enforce field validation, size
  caps, author = yourself) and are invisible to others.
- **Moderation (Prince):** Firestore → `community_items`, filter
  `status == PENDING`. Edit `status` to `APPROVED` to publish,
  `REJECTED` to refuse, `REMOVED` to hide a live item.
- Reports land in `community_reports` (itemId + reason) — check them
  while moderating. Blocks/likes are per-user collections.
- App-side limits: 10 uploads/day per user, payload ≤ 256 KB, strict
  `.apexpreset` validation on upload and download; download ids are
  rewritten so community items never shadow shipped presets.


## Google sign-in (browse public, use gated — 11 Dec 2026)

Everyone can browse APPROVED items; sign-in is required to use
them. Console steps, one time:

1. Authentication → Sign-in method → enable **Google** (support email).
2. Project settings → Android app `com.apexstudio.app` → **Add
   fingerprint**: debug SHA-1
   `33:A6:B6:E9:1B:87:65:E1:1E:90:21:56:1F:AD:5F:4A:EF:4A:18:7B`
   (SHA-256
   `A8:AC:7D:D4:D2:AC:D9:77:03:9F:18:E1:21:5A:43:71:6B:BC:58:6B:19:12:06:DB:FF:16:82:D8:A0:E9:EA:B1`).
   The debug keystore is committed at the repo root (`debug.keystore`,
   debug-only identity) so this fingerprint never changes between CI
   builds. Before a Play release, also add the upload-key and Play
   app-signing SHA-1/SHA-256 fingerprints.
3. Re-download `google-services.json` (it will now contain the web
   OAuth client) and replace `app/google-services.json`. Until then
   the app honestly says Google sign-in is still being set up.
4. Re-publish `firestore.rules` (now rejects anonymous auth and adds
   the `app_config` read rule).

## Email + Facebook sign-in (CapCut-style screen, 21 Dec 2026)

The sign-in screen now offers Google, email and Facebook. Google is
already wired. Email and Facebook are real Firebase flows in code,
but each provider must be switched on once in the browser — Prince
signs in himself, nothing is automated:

1. **Email:** Firebase console → Authentication → Sign-in method →
   **Email/Password** → Enable → Save. That is all; sign-in, create
   account and forgot-password then work in the app.
2. **Facebook:** first create a Meta developer app at
   developers.facebook.com (type: Consumer, add Facebook Login).
   Then Firebase console → Authentication → Sign-in method →
   **Facebook** → Enable → paste the Meta **App ID** and **App
   secret** → Save. Firebase shows an OAuth redirect URI
   (`https://apexstudio-91b12.firebaseapp.com/__/auth/handler`) —
   add that exact URI in the Meta app under Facebook Login →
   Settings → Valid OAuth Redirect URIs. In the app, tapping
   "Sign in with Facebook" opens the browser and the user signs in
   to Facebook himself.
3. Until a provider is enabled, tapping it honestly reports that
   sign-in is still being set up — the button never fakes success.

## Social links after sign-in

Cards ship with defaults in `SocialLinks.kt`. To change any link
without an app update, create/edit Firestore document
`app_config/social_links` with string fields `whatsapp`, `facebook`,
`youtube`, `discord`, `gumroad`, `instagram`, `threads` (https URLs).
That is where the real WhatsApp Channel and Discord invite links go.
