# Preview smoothness — shader precompilation deferral note

Wave 3 smoothness pass (gap report §3) investigated precompiling the
~150 transition/effect GL programs at app startup. It is **deferred**,
deliberately, for architectural reasons — not dropped:

- Media3 creates each effect's `GlShaderProgram` via
  `GlEffect.toGlShaderProgram(context, useHdr)` **on the GL thread of
  the player/exporter that owns it**. Programs are bound to that EGL
  context.
- The GLSL sources live inside private `BaseGlShaderProgram`
  subclasses across `data/adjust`, `data/fx`, `data/effect`,
  `data/animation`, `data/ar`. There is no public API to extract
  (vertex, fragment) source pairs from an instance.
- An honest warm-up therefore needs, in order:
  1. A refactor exposing each effect's shader sources as constants
     (or a registry) — ~150 programs of churn on its own.
  2. A dedicated offscreen EGL14 context thread that compiles them at
     startup.
  3. Shared-context (`eglCreateContext` with share context) plumbing
     so player/exporter contexts can reuse the compiled programs —
     Media3's program lifecycle does not currently accept a
     foreign-context program.

Shipping a partial warm-up (a handful of effects) would add
driver-dependent startup risk for ~5% coverage. The follow-up PR
should start with step 1 (source registry) and measure the
first-transition hitch before/after on a mid-range device.

What Wave 3 shipped instead: preview resolution scaling with adaptive
step-down, thermal tier, scrub sync-frame seeks, and the two-tier
thumbnail cache upgrades — see `data/preview/` and
`data/media/TimelineThumbnailCache.kt`.
