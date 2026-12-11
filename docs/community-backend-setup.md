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

- Every install signs in anonymously → stable uid, no email/password.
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
- Google sign-in provider: pending SHA-1 fingerprint (add later in
  Project settings → Android app → Add fingerprint).
