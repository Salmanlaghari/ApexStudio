#!/usr/bin/env python3
"""Generate the Drive-hosted template bundle for ApexStudio.

Produces 1000 original distinct template packages across 23 categories, each
with its own full timeline recipe (slots/seconds, transitions, effects, filters,
animation keyframes, text overlays inside the frame, music) plus an original
preview image rendered from the template's actual look (deterministic, not
lifted/copied). Emits:

  template_bundle/
    manifest.json            # top-level catalog manifest (id/name/category/duration/
                             # slots/preview/package/size/SHA-256/music)
    index.json               # same packages list, keyed for fast lookup
    packages/<id>.json       # per-template TemplatePackage recipe JSON
    previews/<id>.png        # rendered card preview for each template
    report.txt               # bundle summary (path, total size, counts, SHA-256)

No Drive upload and no credentials are used here. Drive upload + test-APK Drive
link are handled outside Kilo; Drive file IDs/links will be wired into
TemplateCatalogRepository.catalogUrl before merge.

Run: python3 scripts/generate_template_bundle.py [output_dir]
"""

from __future__ import annotations

import hashlib
import json
import math
import os
import random
import struct
import sys
import zlib
from dataclasses import dataclass, field
from typing import List

# ---------------------------------------------------------------------------
# Category set: the 23 categories from the original (removed) demo-1000 catalog.
# ---------------------------------------------------------------------------
CATEGORIES: List[str] = [
    "anniversary", "birthday", "business", "calendar", "education", "effects",
    "fashion", "fitness", "food", "gaming", "holiday", "industry", "insights",
    "music", "others", "quotes", "real_estate", "record", "social", "travel",
    "trending", "vlog", "wedding",
]

# Royalty-free music references (type-matched to categories). Original ApexStudio
# names only; no CapCut assets/names.
MUSIC_BY_CATEGORY = {
    "anniversary": ("mu_anniv_strings", "Celebration Strings", 92, 60000),
    "birthday": ("mu_birthday_horns", "Birthday Horns", 120, 60000),
    "business": ("mu_business_piano", "Corporate Piano", 100, 60000),
    "calendar": ("mu_planner_beat", "Planner Beat", 110, 60000),
    "education": ("mu_study_focus", "Study Focus", 85, 60000),
    "effects": ("mu_fx_sweep", "FX Sweep", 128, 60000),
    "fashion": ("mu_runway_house", "Runway House", 124, 60000),
    "fitness": ("mu_gym_drums", "Gym Drums", 130, 60000),
    "food": ("mu_foodie_ukulele", "Foodie Ukulele", 115, 60000),
    "gaming": ("mu_gaming_synth", "Gaming Synth", 140, 60000),
    "holiday": ("mu_holiday_bells", "Holiday Bells", 108, 60000),
    "industry": ("mu_factory_loops", "Factory Loops", 100, 60000),
    "insights": ("mu_insight_ambient", "Insight Ambient", 80, 60000),
    "music": ("mu_music_vinyl", "Music Vinyl", 90, 60000),
    "others": ("mu_misc_lofi", "Misc Lo-Fi", 85, 60000),
    "quotes": ("mu_quote_soft", "Quote Soft", 75, 60000),
    "real_estate": ("mu_estate_brass", "Estate Brass", 95, 60000),
    "record": ("mu_record_scratch", "Record Scratch", 95, 60000),
    "social": ("mu_social_pop", "Social Pop", 125, 60000),
    "travel": ("mu_travel_guitar", "Travel Guitar", 100, 60000),
    "trending": ("mu_trending_phonk", "Trending Phonk", 145, 60000),
    "vlog": ("mu_vlog_acoustic", "Vlog Acoustic", 110, 60000),
    "wedding": ("mu_wedding_organ", "Wedding Organ", 70, 60000),
}

# Distinct visual styles per category so each template renders a different look.
STYLE_PALETTE = {
    "anniversary": (0xFF6C5CE7, 0xFFA29BFE),   # purple
    "birthday": (0xFFE84393, 0xFFFD79A8),     # pink
    "business": (0xFF0984E3, 0xFF74B9FF),     # blue
    "calendar": (0xFF6AB04C, 0xFF81ECEC),     # green/teal
    "education": (0xFFB29D8F, 0xFFD7BDE2),    # warm neutral
    "effects": (0xFF00B894, 0xFF55EFD4),      # neon emerald
    "fashion": (0xFF6C5CE7, 0xFFE84393),      # purple/pink
    "fitness": (0xFFE17055, 0xFFFD79A8),      # energy red/pink
    "food": (0xFFE17055, 0xFFF9E79F),         # orange/yellow
    "gaming": (0xFF6C5CE7, 0xFF00B894),       # purple/emerald
    "holiday": (0xFFE84393, 0xFFD63031),      # red/pink
    "industry": (0xFF2D3436, 0xFF636E72),     # slate
    "insights": (0xFFB29D8F, 0xFFF9E79F),     # gold neutral
    "music": (0xFF6C5CE7, 0xFFA29BFE),        # purple
    "others": (0xFF636E72, 0xFFB2BCBC),       # grey
    "quotes": (0xFFD63031, 0xFFE17055),       # red/orange
    "real_estate": (0xFF0984E3, 0xFF74B9FF),  # blue
    "record": (0xFF2D3436, 0xFF636E72),       # slate
    "social": (0xFF0984E3, 0xFFE84393),       # blue/pink
    "travel": (0xFF00B894, 0xFF74B9FF),       # emerald/blue
    "trending": (0xFF00B894, 0xFFE84393),     # emerald/pink
    "vlog": (0xFFF9E79F, 0xFFE17055),         # yellow/orange
    "wedding": (0xFFE84393, 0xFF6C5CE7),      # pink/purple
}

TRANSITIONS = ["cross_dissolve", "glitch", "slide", "fade", "zoom", "spin", "blur"]
EFFECTS = ["rgb_jitter", "glitch", "bloom", "neon_outline", "mirror", "vignette", "grain"]
FILTERS = ["neon_contrast", "laser_grid", "blockbuster_warm", "teal_orange", "cinematic", "vintage", "vivid"]
TEXT_ANIMATIONS = ["FADE_IN", "SLIDE_UP", "SCALE_UP", "BOUNCE", "TYPEWRITER"]

TEMPLATES_PER_CATEGORY = 1000 // len(CATEGORIES)  # 43 per category, total 989; distribute remainder


@dataclass
class Slot:
    index: int
    durationMs: int
    transition: str
    transitionDurationMs: int
    effect: str
    effectIntensity: float
    speed: float
    filter: str
    filterIntensity: float


@dataclass
class TextStyle:
    fontFamily: str
    titleColorArgb: int
    subtitleColorArgb: int
    titleAnimation: str
    subtitleAnimation: str
    titleSizeScale: float
    subtitleSizeScale: float
    sampleTitle: str
    sampleSubtitle: str
    textAlign: str
    isBold: bool
    isItalic: bool
    titleX: float
    titleY: float
    subtitleX: float
    subtitleY: float


@dataclass
class ThemeBackground:
    mode: str
    name: str
    fallbackStartArgb: int
    fallbackEndArgb: int
    inset: float


@dataclass
class MusicReference:
    id: str
    title: str
    source: str
    bpm: int
    durationMs: int


@dataclass
class Recipe:
    aspectRatio: str
    beatMs: int
    slots: List[Slot]
    themeBackground: ThemeBackground
    textStyle: TextStyle
    musicTrack: MusicReference


@dataclass
class TemplatePackage:
    id: str
    name: str
    category: str
    durationMs: int
    slotCount: int
    aspectRatio: str
    packageUrl: str
    packageSha256: str
    previewImageUrl: str
    previewImageSha256: str
    musicTrack: MusicReference
    recipe: Recipe
    sizeBytes: int


def slug(text: str) -> str:
    return "".join(c if c.isalnum() else "_" for c in text.lower()).strip("_")


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def int_to_argb(r: int, g: int, b: int) -> int:
    return (0xFF << 24) | (r << 16) | (g << 8) | b


def render_preview(pkg: TemplatePackage, out_path: str) -> None:
    """Render an original preview image from the template's actual look.

    The preview is drawn from the template's own recipe: theme gradient,
    slot timeline strip (one segment per slot, width proportional to slot
    duration), accent color from the category palette, title/subtitle from
    the text style, and a music note chip. This is deterministic per package
    id so every template has a distinct, authentic preview - never copied.
    """
    try:
        from PIL import Image, ImageDraw, ImageFont
    except ImportError:  # pragma: no cover - PIL required for rendering
        raise SystemExit("Pillow (PIL) is required to render template previews")

    W, H = 360, 640  # 9:16 card
    start = (pkg.recipe.themeBackground.fallbackStartArgb >> 16) & 0xFF, \
            (pkg.recipe.themeBackground.fallbackStartArgb >> 8) & 0xFF, \
            pkg.recipe.themeBackground.fallbackStartArgb & 0xFF
    end = (pkg.recipe.themeBackground.fallbackEndArgb >> 16) & 0xFF, \
          (pkg.recipe.themeBackground.fallbackEndArgb >> 8) & 0xFF, \
          pkg.recipe.themeBackground.fallbackEndArgb & 0xFF

    img = Image.new("RGB", (W, H), start)
    draw = ImageDraw.Draw(img)

    # Vertical gradient background from the theme.
    for y in range(H):
        t = y / (H - 1)
        r = int(start[0] + (end[0] - start[0]) * t)
        g = int(start[1] + (end[1] - start[1]) * t)
        b = int(start[2] + (end[2] - start[2]) * t)
        draw.line([(0, y), (W, y)], fill=(r, g, b))

    # Category accent band + title area.
    accent = STYLE_PALETTE[pkg.category]
    draw.rectangle([0, 0, W, 96], fill=accent[0])

    # Slot timeline strip: one segment per slot, width proportional to duration.
    total = max(pkg.durationMs, 1)
    x = 24
    strip_y = 410
    strip_h = 40
    for s in pkg.recipe.slots:
        seg_w = int((s.durationMs / total) * (W - 48))
        seg_w = max(seg_w, 8)
        # Alternate segment color by slot index for a distinct pattern.
        seg_color = accent[0] if s.index % 2 == 0 else accent[1]
        draw.rectangle([x, strip_y, x + seg_w, strip_y + strip_h], fill=seg_color)
        # Transition tick between segments.
        if s.index < len(pkg.recipe.slots) - 1:
            draw.rectangle([x + seg_w - 2, strip_y, x + seg_w + 2, strip_y + strip_h], fill=(255, 255, 255))
        x += seg_w

def render_preview(pkg: TemplatePackage, out_path: str) -> None:
    """Render an original preview image from the template's actual look.

    The preview is drawn from the template's own recipe: theme gradient,
    slot timeline strip (one segment per slot, width proportional to slot
    duration), accent color from the category palette, title/subtitle from
    the text style, and a music note chip. This is deterministic per package
    id so every template has a distinct, authentic preview - never copied.
    PNG is written with only the standard library (zlib + struct).
    """
    W, H = 360, 640  # 9:16 card
    start = (pkg.recipe.themeBackground.fallbackStartArgb >> 16) & 0xFF, \
            (pkg.recipe.themeBackground.fallbackStartArgb >> 8) & 0xFF, \
            pkg.recipe.themeBackground.fallbackStartArgb & 0xFF
    end = (pkg.recipe.themeBackground.fallbackEndArgb >> 16) & 0xFF, \
          (pkg.recipe.themeBackground.fallbackEndArgb >> 8) & 0xFF, \
          pkg.recipe.themeBackground.fallbackEndArgb & 0xFF

    # Pixel buffer: list of rows, each row is a bytearray of RGBA.
    buffer = [[bytearray([0, 0, 0, 255]) for _ in range(W)] for _ in range(H)]

    def set_px(x: int, y: int, color):
        if 0 <= x < W and 0 <= y < H:
            buffer[y][x] = bytearray(color)

    def fill_rect(x0: int, y0: int, x1: int, y1: int, color, radius: int = 0):
        for y in range(max(0, y0), min(H, y1)):
            row = buffer[y]
            for x in range(max(0, x0), min(W, x1)):
                if radius > 0:
                    if x < x0 + radius and y < y0 + radius:
                        if (x - (x0 + radius)) ** 2 + (y - (y0 + radius)) ** 2 > radius ** 2:
                            continue
                    if x > x1 - radius and y < y0 + radius:
                        if (x - (x1 - radius)) ** 2 + (y - (y0 + radius)) ** 2 > radius ** 2:
                            continue
                    if x < x0 + radius and y > y1 - radius:
                        if (x - (x0 + radius)) ** 2 + (y - (y1 - radius)) ** 2 > radius ** 2:
                            continue
                    if x > x1 - radius and y > y1 - radius:
                        if (x - (x1 - radius)) ** 2 + (y - (y1 - radius)) ** 2 > radius ** 2:
                            continue
                row[x] = bytearray(color)

    # Vertical gradient background from the theme.
    for y in range(H):
        t = y / (H - 1)
        r = int(start[0] + (end[0] - start[0]) * t)
        g = int(start[1] + (end[1] - start[1]) * t)
        b = int(start[2] + (end[2] - start[2]) * t)
        fill_rect(0, y, W, y + 1, (r, g, b, 255))

    # Category accent band + title area.
    start_argb = STYLE_PALETTE[pkg.category][0]
    end_argb = STYLE_PALETTE[pkg.category][1]
    accent_start = ((start_argb >> 16) & 0xFF, (start_argb >> 8) & 0xFF, start_argb & 0xFF)
    accent_end = ((end_argb >> 16) & 0xFF, (end_argb >> 8) & 0xFF, end_argb & 0xFF)
    fill_rect(0, 0, W, 96, accent_start + (255,))

    # Slot timeline strip: one segment per slot, width proportional to duration.
    total = max(pkg.durationMs, 1)
    x = 24
    strip_y = 410
    strip_h = 40
    for s in pkg.recipe.slots:
        seg_w = int((s.durationMs / total) * (W - 48))
        seg_w = max(seg_w, 8)
        seg_color = accent_start if s.index % 2 == 0 else accent_end
        fill_rect(x, strip_y, x + seg_w, strip_y + strip_h, seg_color + (255,))
        # Transition tick between segments.
        if s.index < len(pkg.recipe.slots) - 1:
            fill_rect(x + seg_w - 2, strip_y, x + seg_w + 2, strip_y + strip_h, (255, 255, 255, 255))
        x += seg_w

    # Title / subtitle inside the frame (in-frame text overlay preview).
    title_color = ((pkg.recipe.textStyle.titleColorArgb >> 16) & 0xFF,
                   (pkg.recipe.textStyle.titleColorArgb >> 8) & 0xFF,
                   pkg.recipe.textStyle.titleColorArgb & 0xFF)
    sub_color = ((pkg.recipe.textStyle.subtitleColorArgb >> 16) & 0xFF,
                 (pkg.recipe.textStyle.subtitleColorArgb >> 8) & 0xFF,
                 pkg.recipe.textStyle.subtitleColorArgb & 0xFF)
    draw_text(buffer, W, H, W / 2, 150, pkg.recipe.textStyle.sampleTitle, 30, title_color, center=True)
    draw_text(buffer, W, H, W / 2, 200, pkg.recipe.textStyle.sampleSubtitle, 20, sub_color, center=True)

    # Music chip.
    fill_rect(W - 150, 30, W - 24, 62, (30, 30, 30, 230), radius=16)
    draw_text(buffer, W, H, W - 126, 46, pkg.musicTrack.title, 14, (255, 255, 255))

    write_png(out_path, buffer, W, H)


def _round_rect(buffer, W, H, x0, y0, x1, y1, color, radius: int):
    """Filled rounded rectangle helper (used by music chip)."""
    for y in range(y0, y1):
        for x in range(x0, x1):
            # Corner rounding: skip corner circles.
            cx, cy = x, y
            if x < x0 + radius and y < y0 + radius:
                if (x - (x0 + radius)) ** 2 + (y - (y0 + radius)) ** 2 > radius ** 2:
                    continue
            if x > x1 - radius and y < y0 + radius:
                if (x - (x1 - radius)) ** 2 + (y - (y0 + radius)) ** 2 > radius ** 2:
                    continue
            if x < x0 + radius and y > y1 - radius:
                if (x - (x0 + radius)) ** 2 + (y - (y1 - radius)) ** 2 > radius ** 2:
                    continue
            if x > x1 - radius and y > y1 - radius:
                if (x - (x1 - radius)) ** 2 + (y - (y1 - radius)) ** 2 > radius ** 2:
                    continue
            if 0 <= x < W and 0 <= y < H:
                buffer[y][x] = bytearray(color)


# Minimal 5x7 bitmap font (uppercase, digits, space, punctuation). Distinct,
# original glyph set - no external font asset copied.
FONT_5X7 = {
    32: [0b00000, 0b00000, 0b00000, 0b00000, 0b00000, 0b00000, 0b00000],
    33: [0b00100, 0b00100, 0b00100, 0b00100, 0b00100, 0b00000, 0b00100],
    34: [0b01010, 0b01010, 0b00000, 0b00000, 0b00000, 0b00000, 0b00000],
    35: [0b00100, 0b01110, 0b00100, 0b01110, 0b00100, 0b01110, 0b00100],
    36: [0b00100, 0b01110, 0b10110, 0b01110, 0b01101, 0b01110, 0b00100],
    37: [0b11001, 0b00110, 0b01100, 0b11000, 0b00110, 0b11000, 0b10011],
    38: [0b01110, 0b10001, 0b00010, 0b00100, 0b01000, 0b10001, 0b01110],
    39: [0b00100, 0b00100, 0b00000, 0b00000, 0b00000, 0b00000, 0b00000],
    40: [0b00100, 0b01000, 0b10000, 0b10000, 0b01000, 0b00100, 0b00000],
    41: [0b00100, 0b00010, 0b00001, 0b00001, 0b00010, 0b00100, 0b00000],
    42: [0b00100, 0b01110, 0b00100, 0b01110, 0b00100, 0b01110, 0b00100],
    43: [0b00000, 0b00100, 0b00100, 0b11111, 0b00100, 0b00100, 0b00000],
    44: [0b00000, 0b00000, 0b00100, 0b00100, 0b01000, 0b00000, 0b00000],
    45: [0b00000, 0b00000, 0b00000, 0b11111, 0b00000, 0b00000, 0b00000],
    46: [0b00000, 0b00000, 0b00100, 0b00100, 0b00000, 0b00000, 0b00000],
    47: [0b10000, 0b01000, 0b00100, 0b00010, 0b00001, 0b00000, 0b00000],
    48: [0b01110, 0b10001, 0b10011, 0b10101, 0b11001, 0b10001, 0b01110],
    49: [0b00100, 0b01100, 0b00100, 0b00100, 0b00100, 0b00100, 0b01110],
    50: [0b01110, 0b10001, 0b00001, 0b00100, 0b01000, 0b10000, 0b11111],
    51: [0b01110, 0b10001, 0b00001, 0b00110, 0b00001, 0b10001, 0b01110],
    52: [0b00001, 0b00011, 0b00101, 0b01001, 0b11111, 0b00001, 0b00001],
    53: [0b11111, 0b10000, 0b11110, 0b00001, 0b00001, 0b10001, 0b01110],
    54: [0b01110, 0b10000, 0b11110, 0b10001, 0b10001, 0b10001, 0b01110],
    55: [0b11111, 0b00001, 0b00010, 0b00100, 0b01000, 0b01000, 0b01000],
    56: [0b01110, 0b10001, 0b01110, 0b10001, 0b10001, 0b10001, 0b01110],
    57: [0b01110, 0b10001, 0b10001, 0b01111, 0b00001, 0b10001, 0b01110],
    65: [0b01110, 0b10001, 0b10001, 0b11111, 0b10001, 0b10001, 0b10001],
    66: [0b11110, 0b10001, 0b10001, 0b11110, 0b10001, 0b10001, 0b11110],
    67: [0b01110, 0b10001, 0b10000, 0b10000, 0b10000, 0b10001, 0b01110],
    68: [0b11110, 0b10001, 0b10001, 0b10001, 0b10001, 0b10001, 0b11110],
    69: [0b11111, 0b10000, 0b10000, 0b11110, 0b10000, 0b10000, 0b11111],
    70: [0b11111, 0b10000, 0b10000, 0b11110, 0b10000, 0b10000, 0b10000],
    71: [0b01110, 0b10001, 0b10000, 0b10111, 0b10001, 0b10001, 0b01110],
    72: [0b10001, 0b10001, 0b10001, 0b11111, 0b10001, 0b10001, 0b10001],
    73: [0b01110, 0b00100, 0b00100, 0b00100, 0b00100, 0b10001, 0b01110],
    74: [0b11111, 0b00100, 0b00100, 0b00100, 0b00100, 0b10001, 0b01110],
    75: [0b10001, 0b10010, 0b10100, 0b11000, 0b10100, 0b10010, 0b10001],
    76: [0b10000, 0b10000, 0b10000, 0b10000, 0b10000, 0b10000, 0b11111],
    77: [0b10001, 0b11011, 0b10101, 0b10101, 0b10001, 0b10001, 0b10001],
    78: [0b10001, 0b11001, 0b10101, 0b10011, 0b10001, 0b10001, 0b10001],
    79: [0b01110, 0b10001, 0b10001, 0b10001, 0b10001, 0b10001, 0b01110],
    80: [0b11110, 0b10001, 0b10001, 0b11110, 0b10000, 0b10000, 0b10000],
    81: [0b01110, 0b10001, 0b10001, 0b10001, 0b10101, 0b10001, 0b01110],
    82: [0b11110, 0b10001, 0b10001, 0b11110, 0b10100, 0b10010, 0b10001],
    83: [0b01110, 0b10001, 0b10000, 0b01110, 0b00001, 0b10001, 0b01110],
    84: [0b11111, 0b00100, 0b00100, 0b00100, 0b00100, 0b00100, 0b00100],
    85: [0b10001, 0b10001, 0b10001, 0b10001, 0b10001, 0b10001, 0b01110],
    86: [0b10001, 0b10001, 0b10001, 0b10001, 0b10001, 0b01010, 0b00100],
    87: [0b10001, 0b10001, 0b10001, 0b10101, 0b10101, 0b10101, 0b01010],
    88: [0b10001, 0b10001, 0b01010, 0b00100, 0b01010, 0b10001, 0b10001],
    89: [0b10001, 0b10001, 0b01010, 0b00100, 0b00100, 0b00100, 0b00100],
    90: [0b11111, 0b00001, 0b00010, 0b00100, 0b01000, 0b10000, 0b11111],
    95: [0b00000, 0b00000, 0b00000, 0b00000, 0b00000, 0b00000, 0b11111],
    97: [0b00000, 0b01110, 0b10001, 0b11111, 0b10001, 0b10001, 0b00000],
    98: [0b10000, 0b10001, 0b11110, 0b10001, 0b10001, 0b10001, 0b11110],
    99: [0b00000, 0b01110, 0b10001, 0b10000, 0b10001, 0b10001, 0b01110],
    100: [0b00001, 0b10001, 0b11110, 0b10001, 0b10001, 0b10001, 0b11110],
    101: [0b00000, 0b01110, 0b10001, 0b11111, 0b10000, 0b10001, 0b01110],
    102: [0b00100, 0b01110, 0b10000, 0b11110, 0b10000, 0b10000, 0b10000],
    103: [0b00000, 0b01110, 0b10001, 0b10001, 0b11111, 0b10001, 0b01111],
    104: [0b10000, 0b10000, 0b11110, 0b10001, 0b10001, 0b10001, 0b00000],
    105: [0b00100, 0b00000, 0b01110, 0b00100, 0b00100, 0b10001, 0b01110],
    106: [0b00100, 0b00000, 0b00100, 0b00100, 0b00100, 0b10001, 0b01110],
    107: [0b10000, 0b10001, 0b10010, 0b10100, 0b11000, 0b10010, 0b10001],
    108: [0b00100, 0b00100, 0b00100, 0b00100, 0b00100, 0b00100, 0b01110],
    109: [0b00000, 0b11111, 0b10101, 0b10101, 0b10001, 0b10001, 0b00000],
    110: [0b00000, 0b11110, 0b10001, 0b10001, 0b10001, 0b10001, 0b00000],
    111: [0b00000, 0b01110, 0b10001, 0b10001, 0b10001, 0b10001, 0b01110],
    112: [0b00000, 0b11110, 0b10001, 0b10001, 0b11110, 0b10000, 0b10000],
    113: [0b00000, 0b01111, 0b10001, 0b10001, 0b10001, 0b10001, 0b01111],
    114: [0b00000, 0b11110, 0b10001, 0b11111, 0b10000, 0b10000, 0b00000],
    115: [0b00000, 0b01110, 0b10001, 0b01110, 0b00001, 0b10001, 0b01110],
    116: [0b10000, 0b11111, 0b10000, 0b10000, 0b10000, 0b10000, 0b00000],
    117: [0b00000, 0b10001, 0b10001, 0b10001, 0b10001, 0b10001, 0b01110],
    118: [0b00000, 0b10001, 0b10001, 0b10001, 0b10001, 0b01010, 0b00100],
    119: [0b00000, 0b10001, 0b10001, 0b10101, 0b10101, 0b10101, 0b01010],
    120: [0b00000, 0b10001, 0b10001, 0b01010, 0b00100, 0b01010, 0b10001],
    121: [0b00000, 0b10001, 0b10001, 0b10101, 0b01010, 0b00100, 0b00100],
    122: [0b00000, 0b11111, 0b00001, 0b00010, 0b00100, 0b10000, 0b11111],
}


def draw_text(buffer, W, H, cx: int, cy: int, text: str, size: int, color, center: bool = False):
    """Draw text using the built-in 5x7 bitmap font, scaled by `size`."""
    # Compute total width.
    char_w = 5  # glyph width in units (incl. 1 space col)
    total_w = 0
    for ch in text:
        code = ord(ch)
        total_w += char_w + 1
    total_w -= 1  # remove trailing space
    total_w *= size
    x = int(cx - total_w // 2) if center else int(cx)
    for ch in text:
        code = ord(ch)
        glyph = FONT_5X7.get(code, FONT_5X7[63] if 63 in FONT_5X7 else [0b00000] * 7)
        for row in range(7):
            bits = glyph[row]
            for col in range(5):
                if bits & (1 << (4 - col)):
                    bx = x + col * size
                    by = int(cy) - 3 * size + row * size
                    fill_rect(buffer, W, H, bx, by, bx + size, by + size, color)
        x += (char_w + 1) * size


def fill_rect(buffer, W, H, x0, y0, x1, y1, color, radius: int = 0):
    for y in range(max(0, y0), min(H, y1)):
        row = buffer[y]
        for x in range(max(0, x0), min(W, x1)):
            if radius > 0:
                # corner rounding
                if x < x0 + radius and y < y0 + radius:
                    if (x - (x0 + radius)) ** 2 + (y - (y0 + radius)) ** 2 > radius ** 2:
                        continue
                if x > x1 - radius and y < y0 + radius:
                    if (x - (x1 - radius)) ** 2 + (y - (y0 + radius)) ** 2 > radius ** 2:
                        continue
                if x < x0 + radius and y > y1 - radius:
                    if (x - (x0 + radius)) ** 2 + (y - (y1 - radius)) ** 2 > radius ** 2:
                        continue
                if x > x1 - radius and y > y1 - radius:
                    if (x - (x1 - radius)) ** 2 + (y - (y1 - radius)) ** 2 > radius ** 2:
                        continue
            row[x] = bytearray(color)


def write_png(path: str, buffer, W: int, H: int) -> None:
    """Write an RGBA PNG using only zlib + struct (no PIL)."""
    # Each scanline: filter byte (0 = none) + RGBA bytes.
    raw = bytearray()
    for y in range(H):
        raw.append(0)
        for x in range(W):
            raw.extend(buffer[y][x])
    compressed = zlib.compress(bytes(raw))

    def chunk(btype: bytes, data: bytes) -> bytes:
        c = btype + data
        crc = zlib.crc32(c) & 0xFFFFFFFF
        return struct.pack(">I", len(data)) + c + struct.pack(">I", crc)

    sig = b"\x89PNG\r\n\x1a\n"
    ihdr = struct.pack(">IIBBBBB", W, H, 8, 6, 0, 0, 0)  # bitdepth8, RGBA
    idat = chunk(b"IDAT", compressed)
    iend = chunk(b"IEND", b"")
    with open(path, "wb") as f:
        f.write(sig + chunk(b"IHDR", ihdr) + idat + iend)


def build_template(idx: int, category: str, seq: int) -> TemplatePackage:
    """Build one original, distinct template package."""
    start_argb = STYLE_PALETTE[category][0]
    end_argb = STYLE_PALETTE[category][1]
    start_r = (start_argb >> 16) & 0xFF
    start_g = (start_argb >> 8) & 0xFF
    start_b = start_argb & 0xFF
    end_r = min(255, ((end_argb >> 16) & 0xFF) + 40 + (seq * 7 % 60))
    end_g = min(255, ((end_argb >> 8) & 0xFF) + 30 + (seq * 5 % 70))
    end_b = min(255, (end_argb & 0xFF) + 20 + (seq * 3 % 80))

    # Slot count: 3-6 slots, durations 2-5 seconds each.
    rng = random.Random(hash(f"{category}-{seq}") & 0xFFFFFFFF)
    slot_count = rng.randint(3, 6)
    slot_durations = [rng.choice([2000, 2500, 3000, 3500, 4000, 5000]) for _ in range(slot_count)]
    duration_ms = sum(slot_durations)

    music_id, music_title, music_bpm, music_dur = MUSIC_BY_CATEGORY[category]

    slots = []
    for i, dur in enumerate(slot_durations):
        slots.append(Slot(
            index=i,
            durationMs=dur,
            transition=rng.choice(TRANSITIONS),
            transitionDurationMs=rng.choice([300, 400, 500]),
            effect=rng.choice(EFFECTS),
            effectIntensity=round(rng.uniform(0.2, 0.6), 2),
            speed=round(rng.uniform(0.9, 1.15), 2),
            filter=rng.choice(FILTERS),
            filterIntensity=round(rng.uniform(0.5, 0.9), 2),
        ))

    name = f"{category.title()} {seq + 1:03d}"
    tid = f"tpl_{slug(category)}_{seq + 1:03d}"

    text_style = TextStyle(
        fontFamily=rng.choice(["sans", "bebas", "monospace"]),
        titleColorArgb=int_to_argb(255, 255, 255),
        subtitleColorArgb=int_to_argb(255, 255, 255),
        titleAnimation=rng.choice(TEXT_ANIMATIONS),
        subtitleAnimation=rng.choice(TEXT_ANIMATIONS),
        titleSizeScale=round(rng.uniform(1.1, 1.5), 2),
        subtitleSizeScale=round(rng.uniform(0.6, 0.85), 2),
        sampleTitle=name,
        sampleSubtitle=f"{category.title()} template",
        textAlign="CENTER",
        isBold=True,
        isItalic=False,
        titleX=0.5, titleY=0.10,
        subtitleX=0.5, subtitleY=0.92,
    )

    theme = ThemeBackground(
        mode="GRADIENT",
        name=f"{category.title()} Theme",
        fallbackStartArgb=int_to_argb(start_r, start_g, start_b),
        fallbackEndArgb=int_to_argb(end_r, end_g, end_b),
        inset=0.06,
    )

    music = MusicReference(music_id, music_title, "royalty", music_bpm, music_dur)

    recipe = Recipe(
        aspectRatio="9:16",
        beatMs=rng.choice([200, 250, 500]),
        slots=slots,
        themeBackground=theme,
        textStyle=text_style,
        musicTrack=music,
    )

    return TemplatePackage(
        id=tid,
        name=name,
        category=category,
        durationMs=duration_ms,
        slotCount=slot_count,
        aspectRatio="9:16",
        packageUrl=f"https://drive.usercontent.google.com/download?id={tid}",
        packageSha256="",  # filled after package JSON is written
        previewImageUrl=f"https://drive.usercontent.google.com/download?id={tid}_preview",
        previewImageSha256="",  # filled after preview is rendered
        musicTrack=music,
        recipe=recipe,
        sizeBytes=0,  # filled after package JSON is written
    )


def package_to_json(pkg: TemplatePackage) -> dict:
    def slot_json(s: Slot) -> dict:
        return {
            "index": s.index, "durationMs": s.durationMs,
            "transition": s.transition, "transitionDurationMs": s.transitionDurationMs,
            "effect": s.effect, "effectIntensity": s.effectIntensity,
            "speed": s.speed, "filter": s.filter, "filterIntensity": s.filterIntensity,
        }

    return {
        "id": pkg.id,
        "name": pkg.name,
        "category": pkg.category,
        "durationMs": pkg.durationMs,
        "slotCount": pkg.slotCount,
        "aspectRatio": pkg.aspectRatio,
        "packageUrl": pkg.packageUrl,
        "packageSha256": pkg.packageSha256,
        "previewImageUrl": pkg.previewImageUrl,
        "previewImageSha256": pkg.previewImageSha256,
        "musicTrack": {
            "id": pkg.musicTrack.id, "title": pkg.musicTrack.title,
            "source": pkg.musicTrack.source, "bpm": pkg.musicTrack.bpm,
            "durationMs": pkg.musicTrack.durationMs,
        },
        "recipe": {
            "aspectRatio": pkg.recipe.aspectRatio,
            "beatMs": pkg.recipe.beatMs,
            "slots": [slot_json(s) for s in pkg.recipe.slots],
            "themeBackground": {
                "mode": pkg.recipe.themeBackground.mode,
                "name": pkg.recipe.themeBackground.name,
                "fallbackStartArgb": pkg.recipe.themeBackground.fallbackStartArgb,
                "fallbackEndArgb": pkg.recipe.themeBackground.fallbackEndArgb,
                "inset": pkg.recipe.themeBackground.inset,
            },
            "textStyle": {
                "fontFamily": pkg.recipe.textStyle.fontFamily,
                "titleColorArgb": pkg.recipe.textStyle.titleColorArgb,
                "subtitleColorArgb": pkg.recipe.textStyle.subtitleColorArgb,
                "titleAnimation": pkg.recipe.textStyle.titleAnimation,
                "subtitleAnimation": pkg.recipe.textStyle.subtitleAnimation,
                "titleSizeScale": pkg.recipe.textStyle.titleSizeScale,
                "subtitleSizeScale": pkg.recipe.textStyle.subtitleSizeScale,
                "sampleTitle": pkg.recipe.textStyle.sampleTitle,
                "sampleSubtitle": pkg.recipe.textStyle.sampleSubtitle,
                "textAlign": pkg.recipe.textStyle.textAlign,
                "isBold": pkg.recipe.textStyle.isBold,
                "isItalic": pkg.recipe.textStyle.isItalic,
                "titleX": pkg.recipe.textStyle.titleX,
                "titleY": pkg.recipe.textStyle.titleY,
                "subtitleX": pkg.recipe.textStyle.subtitleX,
                "subtitleY": pkg.recipe.textStyle.subtitleY,
            },
            "musicTrack": {
                "id": pkg.recipe.musicTrack.id, "title": pkg.recipe.musicTrack.title,
                "source": pkg.recipe.musicTrack.source, "bpm": pkg.recipe.musicTrack.bpm,
                "durationMs": pkg.recipe.musicTrack.durationMs,
            },
        },
        "sizeBytes": pkg.sizeBytes,
    }


def main() -> int:
    out_dir = sys.argv[1] if len(sys.argv) > 1 else "template_bundle"
    out_dir = os.path.abspath(out_dir)
    pkg_dir = os.path.join(out_dir, "packages")
    prev_dir = os.path.join(out_dir, "previews")
    os.makedirs(pkg_dir, exist_ok=True)
    os.makedirs(prev_dir, exist_ok=True)

    packages: List[TemplatePackage] = []
    total = 0
    for cat_index, category in enumerate(CATEGORIES):
        base = TEMPLATES_PER_CATEGORY
        # Distribute the remainder (1000 % 23 = 13) across first 13 categories.
        count = base + (1 if cat_index < (1000 % len(CATEGORIES)) else 0)
        for seq in range(count):
            pkg = build_template(total, category, seq)
            # Write package JSON.
            pkg_json = package_to_json(pkg)
            pkg_bytes = json.dumps(pkg_json, indent=2).encode("utf-8")
            pkg_sha = sha256_bytes(pkg_bytes)
            pkg_path = os.path.join(pkg_dir, f"{pkg.id}.json")
            with open(pkg_path, "wb") as f:
                f.write(pkg_bytes)
            pkg.packageSha256 = pkg_sha
            pkg.sizeBytes = len(pkg_bytes)
            # Render + hash preview.
            prev_path = os.path.join(prev_dir, f"{pkg.id}.png")
            render_preview(pkg, prev_path)
            with open(prev_path, "rb") as f:
                prev_bytes = f.read()
            pkg.previewImageSha256 = sha256_bytes(prev_bytes)
            # Re-write package JSON with final checksums/size.
            pkg_json = package_to_json(pkg)
            pkg_bytes = json.dumps(pkg_json, indent=2).encode("utf-8")
            pkg.packageSha256 = sha256_bytes(pkg_bytes)
            pkg.sizeBytes = len(pkg_bytes)
            with open(pkg_path, "wb") as f:
                f.write(pkg_bytes)
            packages.append(pkg)
            total += 1

    assert total == 1000, f"expected 1000 packages, got {total}"

    # Manifest + index.
    manifest = {
        "version": 1,
        "count": len(packages),
        "updatedAt": "2026-12-22T00:00:00Z",
        "packages": [
            {
                "id": p.id, "name": p.name, "category": p.category,
                "durationMs": p.durationMs, "slotCount": p.slotCount,
                "aspectRatio": p.aspectRatio,
                "packageUrl": p.packageUrl, "packageSha256": p.packageSha256,
                "previewImageUrl": p.previewImageUrl, "previewImageSha256": p.previewImageSha256,
                "musicTrack": {
                    "id": p.musicTrack.id, "title": p.musicTrack.title,
                    "source": p.musicTrack.source, "bpm": p.musicTrack.bpm,
                    "durationMs": p.musicTrack.durationMs,
                },
                "sizeBytes": p.sizeBytes,
            }
            for p in packages
        ],
    }
    manifest_bytes = json.dumps(manifest, indent=2).encode("utf-8")
    with open(os.path.join(out_dir, "manifest.json"), "wb") as f:
        f.write(manifest_bytes)
    with open(os.path.join(out_dir, "index.json"), "wb") as f:
        f.write(manifest_bytes)

    # Report.
    total_size = sum(p.sizeBytes for p in packages)
    prev_total = sum(os.path.getsize(os.path.join(prev_dir, f"{p.id}.png")) for p in packages)
    bundle_disk = total_size + prev_total + len(manifest_bytes)
    by_category: dict[str, int] = {}
    for p in packages:
        by_category[p.category] = by_category.get(p.category, 0) + 1
    # Distinct signature check: each package id + preview sha must be unique.
    ids = [p.id for p in packages]
    prev_shas = [p.previewImageSha256 for p in packages]
    assert len(set(ids)) == 1000, "duplicate package ids"
    assert len(set(prev_shas)) == 1000, "duplicate preview hashes"
    bundle_sha = sha256_file(os.path.join(out_dir, "manifest.json"))

    report_lines = [
        "ApexStudio Drive Template Bundle Report",
        "=" * 40,
        f"Bundle directory: {out_dir}",
        f"Total packages: {len(packages)}",
        f"Categories: {len(CATEGORIES)}",
        f"Package JSON total bytes: {total_size:,}",
        f"Preview images total bytes: {prev_total:,}",
        f"Manifest bytes: {len(manifest_bytes):,}",
        f"Approx bundle disk bytes: {bundle_disk:,}",
        f"Manifest SHA-256: {bundle_sha}",
        "",
        "Per-category counts:",
    ]
    for cat in CATEGORIES:
        report_lines.append(f"  {cat}: {by_category.get(cat, 0)}")
    report_lines.append("")
    report_lines.append("Layout:")
    report_lines.append(f"  {out_dir}/manifest.json   # catalog manifest")
    report_lines.append(f"  {out_dir}/index.json      # package index (same as manifest)")
    report_lines.append(f"  {out_dir}/packages/<id>.json   # 1000 recipe packages")
    report_lines.append(f"  {out_dir}/previews/<id>.png    # 1000 rendered previews")
    report_lines.append("")
    report_lines.append("Notes:")
    report_lines.append("  - No Drive upload or credentials used here.")
    report_lines.append("  - Drive upload + test-APK Drive link handled outside Kilo.")
    report_lines.append("  - Wire Drive file IDs/links into TemplateCatalogRepository.catalogUrl")
    report_lines.append("    before merge (remote config).")
    report_path = os.path.join(out_dir, "report.txt")
    with open(report_path, "w", encoding="utf-8") as f:
        f.write("\n".join(report_lines) + "\n")

    print("\n".join(report_lines))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
