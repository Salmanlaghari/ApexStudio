# AI Lab (Tier A — on-device, free)

AI Lab is one honest screen for the 21 on-device AI features already in the
repo (`ai/AiFeatureRegistry.kt`). It adds no model, dependency, API key or
network call of its own, and no generative AI.

- Status comes verbatim from `AiFeatureRegistry` (`READY / MODEL_REQUIRED /
  MODEL_MISSING / ENGINE_UNAVAILABLE`); the screen never claims every feature
  works. Model bytes do not prove preview/export integration.
- 13 model files are integrity-pinned in `assets/models/models.lock.json`.
  Default release builds bundle 3 model weights (selfie segmenter, ESPCN
  super-resolution, face landmarker) plus small alignment config JSONs; the
  other weights arrive only through the existing user-tapped "Optional AI
  models" dialog (`ModelDownloadsDialog`) or
  `-PincludeBundledAiModels=true`.
- Only the 10 features with a real editor destination get an "Open" button,
  routed to real `EditorScreen` entry workspaces: `ai` (AiTools panel),
  `captions`, `hd-enhance`, `bg-removal`. Informational entries (gesture
  control, content moderation with no validated classifier, debug-only
  candy-9 style transfer, hand landmarks) get no action.
- Entry point: bottom nav "AI Lab" tab (`ApexRoot.kt`, tab id `ai-lab`).

Files: `data/ailab/AiLabCatalog.kt` (pure capability map),
`ui/screens/ailab/AiLabScreen.kt`, `AiLabCatalogTest.kt` (7 JVM tests).
