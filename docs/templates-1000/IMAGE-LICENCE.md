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

Only **two** licensed photographic images were successfully downloaded and
licence-verified in this sandbox before the blocker below took effect:

- `app/src/main/assets/demo/apex_neon_beat_card.jpg` — portrait 720×1280 thumbnail
  (also copied to `docs/demo/apex_neon_beat_card.jpg`). Used by the Apex Neon Beat
  demo card and phone-frame preview.
- `docs/demo/IMAGE-LICENCE.md` — full source/licence record for that image.

That image is **Neon Night 1** by Billie Grace Ward, sourced from Wikimedia Commons
(originally Flickr), licensed **Creative Commons Attribution 2.0 Generic (CC BY 2.0)**:
https://creativecommons.org/licenses/by/2.0
Source page: https://commons.wikimedia.org/wiki/File:Neon_Night_1_(22755978604).jpg
Original: https://www.flickr.com/photos/wwward0/22755978604/
Attribution: Billie Grace Ward, CC BY 2.0 (cropped to portrait 9:16 and resized).

A second image (Quebec City at night, CC0) was downloaded and licence-verified
during testing but is not yet mapped to a category card.

## Image acquisition blocker (genuine)

Bulk acquisition of a verified-licence real-image pool is **not achievable in this
sandbox**. The attempts and errors were:

1. **Wikimedia Commons search works** — category-relevant image search results are
   returned (e.g. `neon city night`, `people friends party`, `wedding anniversary couple`).
2. **Direct image download works** with a browser user-agent and spaced requests
   (e.g. the 8.7 MB Quebec City CC0 JPEG downloaded successfully).
3. **Licence verification fails reliably** — the Commons `imageinfo` `extmetadata`
   `LicenseShortName` / `License` / `UsageTerms` fields are empty or inconsistent for
   the overwhelming majority of images. The same image (e.g. Quebec City CC0) returns
   a licence on one call and empty on the next. A downloaded image therefore cannot be
   attributed to a verified licence, so it cannot be ethically bundled or recorded in
   this file with a licence.

Because every card image requires a verified source + licence + licence URL, no
category card image could be bundled with confidence. The placeholder card paths
`demo-1000/<slug>/card_<index>.jpg` referenced by the templates therefore resolve to
the **opaque procedural gradient fallback** (teal / category colour), so cards never
go black — but they are not real photographs.

## Categories affected

All 23 categories are affected by this blocker:
Trending, Social, Holiday, Calendar, Anniversary, Record, Effects, Industry, Business,
Insights, Wedding, Birthday, Travel, Vlog, Music, Gaming, Fashion, Food, Fitness,
Education, Real Estate, Quotes, Others.

None has ≥3 distinct verified real card images.

## What Prince needs to supply

To complete the card pool, Prince should supply one CC0 / CC-BY / otherwise
redistributable photographic image per category slot (12 per category × 23 categories
= 264 images, or fewer reused with different crops/grades), placed at
`app/src/main/assets/demo-1000/<slug>/card_<index>.jpg`, and record each source,
creator and licence URL in this file. No CapCut or copyrighted images may be used.

Until then, every card renders the procedural opaque gradient fallback and the demo
is fully functional without any downloaded image.

## No CapCut or copyrighted assets

No CapCut images are used. Every graphic that is not a licensed photograph
(glow, frame, grid, timeline, badges, chips, gradients) is original ApexStudio
procedural CSS/SVG (in the demo HTML) or Compose drawing (in the app).
