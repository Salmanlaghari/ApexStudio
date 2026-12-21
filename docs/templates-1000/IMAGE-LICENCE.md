# Image Licence — 1000+ Template Card Pool

This document records the real-image pool used for template cards in the
v2 1000+ template library (`com.apexstudio.app.data.template.v2.ApexTemplates1000`).

## Image pool strategy

Downloading and bundling 1000+ unique photographic images would bloat the app far
beyond acceptable size. Following the CapCut-style layout guidance, the library
uses a **curated licensed real-image pool per category with different crops,
grades and layouts**, so cards in the same category still look visibly different,
plus a **procedural opaque gradient fallback** if an image fails to load.

Every template references `assetPath = "demo-1000/<category-slug>/card_<index>.jpg"`
(12 deterministic images per category, indexed `card_0.jpg` ... `card_11.jpg`). If
the image asset cannot be loaded, the theme background falls back to the template's
opaque `fallbackStartArgb` / `fallbackEndArgb` teal / category-colour gradient, so
cards and previews never go black.

## Images in this repo

Only one licensed photographic image has been downloaded into the sandbox for the
demo (Apex Neon Beat) and the v2 placeholder pool:

- `app/src/main/assets/demo/apex_neon_beat_card.jpg` — portrait 720×1280 thumbnail
  (also copied to `docs/demo/apex_neon_beat_card.jpg`)
- `docs/demo/IMAGE-LICENCE.md` — full source/licence record for that image

That image is **Neon Night 1** by Billie Grace Ward, sourced from Wikimedia Commons
(originally Flickr), licensed **Creative Commons Attribution 2.0 Generic (CC BY 2.0)**:
https://creativecommons.org/licenses/by/2.0
Source page: https://commons.wikimedia.org/wiki/File:Neon_Night_1_(22755978604).jpg
Original: https://www.flickr.com/photos/wwward0/22755978604/
Attribution: Billie Grace Ward, CC BY 2.0 (cropped to portrait 9:16 and resized).

## What Prince needs to supply

The placeholder image paths `demo-1000/<slug>/card_<index>.jpg` are **not** yet
bundled in the repo (only the single neon demo image above is present). Until a
curated licensed photo pool is downloaded and placed at those paths, every card
renders the **procedural opaque teal/category-colour gradient fallback** — so the
demo is fully functional without any downloaded image.

To complete the card pool, Prince should supply one CC0 / CC-BY / otherwise
redistributable photographic image per category slot (12 per category × 22
categories = 264 images, or fewer reused with different crops/grades), placed at
`app/src/main/assets/demo-1000/<slug>/card_<index>.jpg`, and record each source,
creator and licence URL in this file. No CapCut or copyrighted images may be used.

## No CapCut or copyrighted assets

No CapCut images are used. Every graphic that is not a licensed photograph
(glow, frame, grid, timeline, badges, chips, gradients) is original ApexStudio
procedural CSS/SVG (in the demo HTML) or Compose drawing (in the app).
