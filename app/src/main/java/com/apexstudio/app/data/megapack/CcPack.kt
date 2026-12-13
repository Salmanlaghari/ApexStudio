package com.apexstudio.app.data.megapack

/**
 * Big CC Pack (Prince order, 11 Dec 2026) — 84 NEW original colour
 * grades on top of the 44 shipped CCs, organised in plain-language
 * groups a first-time user understands ("Warm & Golden", "Skin &
 * Beauty", "Night & Neon"...). Every name, description and grade
 * value below is authored for ApexStudio; nothing is copied from
 * any other app's pack. Distinctness (pairwise grade distance,
 * including against the original 44) is enforced by CcPackTest.
 *
 * Grades render through the same MegaPreset grade path as the
 * original CCs (thumbnails on the user's clip, live preview,
 * one-tap apply), and the whole pack exports as one shareable
 * `.apexpreset` bundle via [ApexPresetFile] (multi-preset format).
 */
object CcPack {

    /** Plain-language groups, in display order. */
    val groups: List<String> = listOf(
        PowerfulEditionAePack.GROUP, HdrReadyPack.GROUP, SpecialEditionPack.GROUP, SkinTunePack.GROUP, "AE CC", "Bright & Clean", "Warm & Golden", "Cool & Fresh", "Soft & Dreamy", "Moody & Dark", "Vintage & Film", "Skin & Beauty", "Night & Neon", "Vivid & Pop", "Nature", "Food", "Black & White"
    )

    private fun grade(
        group: String, id: String, name: String, desc: String,
        brightness: Float = 0f, contrast: Float = 0f, saturation: Float = 0f,
        highlights: Float = 0f, shadows: Float = 0f, warmth: Float = 0f,
        tint: Float = 0f
    ) = MegaPreset(
        id = id, name = name, category = MegaCategory.CCS, description = desc,
        group = group, grade = MegaGrade(brightness, contrast, saturation, highlights, shadows, warmth, tint)
    )

    val presets: List<MegaPreset> = listOf(
        // ---- Bright & Clean ----
        grade("Bright & Clean", "cc2_daylight_fresh", "Daylight Fresh", "Clean bright daylight for everyday vlogs.",
            brightness = 0.1f, contrast = 0.08f, saturation = 0.06f, highlights = 0.08f, shadows = 0.04f, warmth = -0.06f),
        grade("Bright & Clean", "cc2_white_room", "White Room", "Airy white balance for indoor talking videos.",
            brightness = 0.13f, contrast = 0.04f, saturation = -0.04f, highlights = 0.12f, shadows = 0.08f, warmth = -0.1f, tint = 0.02f),
        grade("Bright & Clean", "cc2_morning_window", "Morning Window", "Soft window light, gentle and clear.",
            brightness = 0.08f, contrast = -0.1f, saturation = -0.06f, highlights = 0.1f, shadows = 0.14f, warmth = 0.12f, tint = -0.04f),
        grade("Bright & Clean", "cc2_crisp_vlog", "Crisp Vlog", "Sharp clean look for face-camera vlogs.",
            brightness = 0.07f, contrast = 0.14f, saturation = 0.1f, highlights = 0.04f, warmth = -0.02f),
        grade("Bright & Clean", "cc2_snow_glass", "Snow Glass", "Bright cool clarity for winter and glass.",
            brightness = 0.12f, contrast = 0.1f, saturation = -0.08f, highlights = 0.1f, shadows = 0.06f, warmth = -0.22f, tint = 0.06f),
        grade("Bright & Clean", "cc2_paper_white", "Paper White", "Matte bright whites, calm and minimal.",
            brightness = 0.16f, contrast = -0.16f, saturation = -0.18f, highlights = 0.18f, shadows = 0.16f, warmth = -0.12f),
        grade("Bright & Clean", "cc2_clean_air", "Clean Air", "Light fresh airiness for travel clips.",
            brightness = 0.09f, contrast = 0.02f, saturation = 0.08f, highlights = 0.1f, shadows = 0.06f, warmth = -0.14f, tint = -0.04f),
        // ---- Warm & Golden ----
        grade("Warm & Golden", "cc2_honey_sun", "Honey Sun", "Golden honey warmth for sunny days.",
            brightness = 0.03f, saturation = 0.26f, highlights = 0.04f, shadows = -0.02f, warmth = 0.44f, tint = 0.12f),
        grade("Warm & Golden", "cc2_amber_evening", "Amber Evening", "Deep amber glow for evenings.",
            brightness = 0.02f, contrast = 0.1f, saturation = 0.14f, highlights = 0.02f, shadows = -0.04f, warmth = 0.48f, tint = 0.1f),
        grade("Warm & Golden", "cc2_copper_glow", "Copper Glow", "Coppery warm shine for portraits.",
            brightness = 0.04f, contrast = 0.12f, saturation = 0.12f, highlights = 0.06f, shadows = -0.02f, warmth = 0.3f, tint = 0.16f),
        grade("Warm & Golden", "cc2_sand_dune", "Sand Dune", "Warm sandy tones for desert and beach.",
            brightness = 0.11f, contrast = -0.04f, saturation = 0.04f, highlights = 0.16f, shadows = 0.08f, warmth = 0.28f, tint = -0.08f),
        grade("Warm & Golden", "cc2_fireplace", "Fireplace Warm", "Cozy firelight warmth for indoors.",
            contrast = 0.06f, saturation = 0.1f, highlights = -0.02f, warmth = 0.52f, tint = 0.14f),
        grade("Warm & Golden", "cc2_golden_field", "Golden Field", "Golden fields and harvest light.",
            brightness = 0.05f, contrast = 0.06f, saturation = 0.24f, highlights = 0.06f, warmth = 0.36f, tint = -0.06f),
        grade("Warm & Golden", "cc2_sunset_kiss", "Sunset Kiss", "Soft pink-gold sunset for couples.",
            brightness = 0.06f, contrast = -0.02f, saturation = 0.16f, highlights = 0.12f, shadows = 0.06f, warmth = 0.3f, tint = 0.24f),
        // ---- Cool & Fresh ----
        grade("Cool & Fresh", "cc2_ice_water", "Ice Water", "Icy clean blue for water and pools.",
            brightness = 0.05f, contrast = 0.08f, saturation = 0.06f, highlights = 0.06f, shadows = 0.04f, warmth = -0.38f, tint = -0.06f),
        grade("Cool & Fresh", "cc2_mint_breeze", "Mint Breeze", "Fresh mint coolness for summer clips.",
            brightness = 0.08f, saturation = 0.04f, highlights = 0.1f, shadows = 0.08f, warmth = -0.2f, tint = -0.18f),
        grade("Cool & Fresh", "cc2_steel_blue", "Steel Blue", "Strong steel blue for city and tech.",
            contrast = 0.16f, saturation = -0.06f, highlights = 0.02f, shadows = -0.06f, warmth = -0.34f, tint = 0.08f),
        grade("Cool & Fresh", "cc2_rainy_day", "Rainy Day", "Cool grey-blue for rain and clouds.",
            brightness = 0.03f, contrast = -0.06f, saturation = -0.16f, highlights = 0.04f, shadows = 0.1f, warmth = -0.26f, tint = 0.04f),
        grade("Cool & Fresh", "cc2_ocean_air", "Ocean Air", "Sea-breeze blues for beach videos.",
            brightness = 0.07f, contrast = 0.06f, saturation = 0.14f, highlights = 0.08f, shadows = 0.02f, warmth = -0.28f, tint = -0.1f),
        grade("Cool & Fresh", "cc2_frost_morning", "Frost Morning", "Pale frosty morning light.",
            brightness = 0.11f, contrast = -0.02f, saturation = -0.12f, highlights = 0.14f, shadows = 0.12f, warmth = -0.3f, tint = 0.1f),
        grade("Cool & Fresh", "cc2_aqua_pop", "Aqua Pop", "Bright aqua colour for pools and fun.",
            brightness = 0.05f, contrast = 0.1f, saturation = 0.3f, highlights = 0.06f, warmth = -0.3f, tint = -0.14f),
        // ---- Soft & Dreamy ----
        grade("Soft & Dreamy", "cc2_cloud_soft", "Cloud Soft", "Dreamy cloud softness, low contrast.",
            brightness = 0.15f, contrast = -0.26f, saturation = -0.12f, highlights = 0.2f, shadows = 0.24f, warmth = -0.02f, tint = 0.1f),
        grade("Soft & Dreamy", "cc2_dream_milk", "Dream Milk", "Milky dream glow for romantic clips.",
            brightness = 0.17f, contrast = -0.22f, saturation = -0.04f, highlights = 0.22f, shadows = 0.2f, warmth = 0.16f, tint = 0.14f),
        grade("Soft & Dreamy", "cc2_silk_light", "Silk Light", "Silky smooth light for beauty shots.",
            brightness = 0.08f, contrast = -0.18f, saturation = 0.1f, highlights = 0.1f, shadows = 0.06f, warmth = 0.02f, tint = 0.02f),
        grade("Soft & Dreamy", "cc2_fairy_dust", "Fairy Dust", "Sparkling soft pastel magic.",
            brightness = 0.12f, contrast = -0.08f, saturation = 0.14f, highlights = 0.18f, shadows = 0.14f, warmth = 0.02f, tint = 0.18f),
        grade("Soft & Dreamy", "cc2_moon_milk", "Moon Milk", "Pale moonlit softness for night scenes.",
            brightness = 0.06f, contrast = -0.14f, saturation = -0.14f, highlights = 0.1f, shadows = 0.16f, warmth = -0.2f, tint = 0.12f),
        grade("Soft & Dreamy", "cc2_peach_cloud", "Peach Cloud", "Peachy soft clouds for lifestyle.",
            brightness = 0.13f, contrast = -0.14f, saturation = 0.08f, highlights = 0.16f, shadows = 0.14f, warmth = 0.2f, tint = 0.16f),
        grade("Soft & Dreamy", "cc2_soft_memory", "Soft Memory", "Gentle faded memory feeling.",
            brightness = 0.1f, contrast = -0.18f, saturation = -0.18f, highlights = 0.1f, shadows = 0.22f, warmth = 0.1f, tint = 0.06f),
        // ---- Moody & Dark ----
        grade("Moody & Dark", "cc2_dark_story", "Dark Story", "Dark cinematic mood for stories.",
            brightness = -0.06f, contrast = 0.26f, saturation = -0.1f, highlights = -0.08f, shadows = -0.22f, warmth = -0.06f, tint = 0.02f),
        grade("Moody & Dark", "cc2_shadow_room", "Shadow Room", "Deep shadows for indoor drama.",
            brightness = -0.08f, contrast = 0.22f, saturation = -0.04f, highlights = -0.04f, shadows = -0.26f, warmth = 0.04f),
        grade("Moody & Dark", "cc2_storm_mood", "Storm Mood", "Heavy storm clouds and tension.",
            brightness = -0.04f, contrast = 0.2f, saturation = -0.22f, highlights = -0.1f, shadows = -0.16f, warmth = -0.22f, tint = 0.06f),
        grade("Moody & Dark", "cc2_midnight_city", "Midnight City", "Dark city night with cool shadows.",
            brightness = -0.05f, contrast = 0.24f, saturation = 0.08f, shadows = -0.24f, warmth = -0.26f, tint = 0.1f),
        grade("Moody & Dark", "cc2_grave_silence", "Grave Silence", "Cold drained silence for sad scenes.",
            brightness = -0.07f, contrast = 0.18f, saturation = -0.38f, highlights = -0.12f, shadows = -0.2f, warmth = -0.18f, tint = 0.08f),
        grade("Moody & Dark", "cc2_blood_moon", "Blood Moon", "Dark red moon mood for horror.",
            brightness = -0.06f, contrast = 0.28f, saturation = -0.02f, highlights = -0.06f, shadows = -0.24f, warmth = 0.14f, tint = 0.3f),
        grade("Moody & Dark", "cc2_ash_dark", "Ash Dark", "Ashen dark grade, almost colourless.",
            brightness = -0.03f, contrast = 0.24f, saturation = -0.48f, highlights = -0.04f, shadows = -0.18f, warmth = -0.04f, tint = 0.02f),
        // ---- Vintage & Film ----
        grade("Vintage & Film", "cc2_old_photo", "Old Photo", "Faded old-photo colours from the past.",
            brightness = 0.07f, contrast = -0.14f, saturation = -0.3f, highlights = 0.02f, shadows = 0.2f, warmth = 0.22f, tint = 0.1f),
        grade("Vintage & Film", "cc2_film_70s", "Film 70s", "Warm 70s film colours.",
            brightness = 0.04f, contrast = -0.04f, saturation = -0.06f, highlights = 0.04f, shadows = 0.12f, warmth = 0.34f, tint = 0.12f),
        grade("Vintage & Film", "cc2_film_90s", "Film 90s", "90s home-video colour and softness.",
            brightness = 0.03f, contrast = -0.02f, saturation = 0.14f, highlights = 0.04f, shadows = 0.06f, warmth = 0.1f, tint = -0.02f),
        grade("Vintage & Film", "cc2_kodak_warm", "Warm Film Roll", "Classic warm film-roll tones.",
            brightness = 0.02f, contrast = 0.12f, saturation = 0.22f, highlights = 0.02f, warmth = 0.34f, tint = 0.1f),
        grade("Vintage & Film", "cc2_faded_poster", "Faded Poster", "Sun-faded poster colours.",
            brightness = 0.09f, contrast = -0.16f, saturation = -0.22f, highlights = 0.06f, shadows = 0.18f, warmth = 0.14f, tint = 0.14f),
        grade("Vintage & Film", "cc2_retro_tv", "Retro TV", "Old TV broadcast colours.",
            brightness = 0.03f, contrast = 0.1f, saturation = 0.2f, highlights = 0.02f, shadows = 0.04f, warmth = 0.08f, tint = -0.08f),
        grade("Vintage & Film", "cc2_dusty_reel", "Dusty Reel", "Dusty archive reel feeling.",
            brightness = 0.06f, contrast = -0.1f, saturation = -0.34f, shadows = 0.16f, warmth = 0.28f, tint = 0.08f),
        // ---- Skin & Beauty ----
        grade("Skin & Beauty", "cc2_skin_glow", "Skin Glow", "Healthy glowing skin for selfies.",
            brightness = 0.09f, contrast = -0.06f, saturation = 0.08f, highlights = 0.12f, shadows = 0.1f, warmth = 0.14f, tint = 0.1f),
        grade("Skin & Beauty", "cc2_beauty_soft", "Beauty Soft", "Soft beauty light, smooth and kind.",
            brightness = 0.12f, contrast = -0.12f, saturation = 0.02f, highlights = 0.16f, shadows = 0.14f, warmth = 0.1f, tint = 0.12f),
        grade("Skin & Beauty", "cc2_warm_skin", "Warm Skin", "Warm natural skin tones.",
            brightness = 0.09f, contrast = -0.08f, highlights = 0.12f, shadows = 0.1f, warmth = 0.18f, tint = 0.04f),
        grade("Skin & Beauty", "cc2_fresh_face", "Fresh Face", "Fresh clean face for makeup videos.",
            brightness = 0.1f, contrast = -0.04f, saturation = 0.1f, highlights = 0.12f, shadows = 0.08f, warmth = 0.02f, tint = 0.06f),
        grade("Skin & Beauty", "cc2_rose_beauty", "Rose Beauty", "Rosy beauty glow for portraits.",
            brightness = 0.13f, contrast = -0.14f, saturation = 0.16f, highlights = 0.18f, shadows = 0.14f, warmth = 0.06f, tint = 0.34f),
        grade("Skin & Beauty", "cc2_golden_skin", "Golden Skin", "Golden tan skin for sunny portraits.",
            brightness = 0.04f, contrast = 0.14f, saturation = 0.06f, highlights = 0.02f, shadows = -0.08f, warmth = 0.22f, tint = 0.18f),
        grade("Skin & Beauty", "cc2_porcelain", "Porcelain Skin", "Pale porcelain skin, soft and bright.",
            brightness = 0.14f, contrast = -0.1f, saturation = -0.08f, highlights = 0.18f, shadows = 0.14f, warmth = -0.06f, tint = 0.08f),
        // ---- Night & Neon ----
        grade("Night & Neon", "cc2_neon_street", "Neon Street", "Neon street lights at night.",
            brightness = -0.05f, contrast = 0.26f, saturation = 0.42f, highlights = 0.02f, shadows = -0.2f, warmth = -0.22f, tint = 0.28f),
        grade("Night & Neon", "cc2_cyber_night", "Cyber Night", "Cyber blue-pink night city.",
            brightness = -0.03f, contrast = 0.22f, saturation = 0.28f, highlights = 0.02f, shadows = -0.18f, warmth = -0.3f, tint = 0.3f),
        grade("Night & Neon", "cc2_party_lights", "Party Lights", "Colourful party light energy.",
            brightness = 0.02f, contrast = 0.14f, saturation = 0.42f, highlights = 0.08f, shadows = -0.06f, warmth = 0.02f, tint = 0.18f),
        grade("Night & Neon", "cc2_club_violet", "Club Violet", "Violet club and stage lighting.",
            brightness = -0.02f, contrast = 0.16f, saturation = 0.3f, highlights = 0.04f, shadows = -0.12f, warmth = -0.12f, tint = 0.42f),
        grade("Night & Neon", "cc2_night_drive", "Night Drive", "Night drive city glow.",
            brightness = -0.04f, contrast = 0.18f, saturation = 0.16f, highlights = 0.02f, shadows = -0.16f, warmth = -0.2f, tint = 0.06f),
        grade("Night & Neon", "cc2_laser_green", "Laser Green", "Laser green stage energy.",
            brightness = -0.01f, contrast = 0.18f, saturation = 0.26f, highlights = 0.04f, shadows = -0.1f, warmth = -0.06f, tint = -0.34f),
        grade("Night & Neon", "cc2_city_bokeh", "City Bokeh", "Soft city lights bokeh mood.",
            brightness = 0.01f, contrast = 0.06f, saturation = 0.2f, highlights = 0.14f, shadows = 0.02f, warmth = -0.1f, tint = 0.14f),
        // ---- Vivid & Pop ----
        grade("Vivid & Pop", "cc2_colour_boom", "Colour Boom", "Maximum colour boom for fun edits.",
            brightness = 0.04f, contrast = 0.16f, saturation = 0.58f, highlights = 0.06f, shadows = -0.02f, warmth = 0.06f, tint = 0.06f),
        grade("Vivid & Pop", "cc2_tropical_pop", "Tropical Pop", "Tropical holiday colours.",
            brightness = 0.06f, contrast = 0.1f, saturation = 0.44f, highlights = 0.08f, warmth = 0.12f, tint = -0.1f),
        grade("Vivid & Pop", "cc2_festival_colour", "Festival Colour", "Festival colours, bright and happy.",
            brightness = 0.04f, contrast = 0.14f, saturation = 0.56f, highlights = 0.06f, shadows = -0.02f, warmth = 0.16f, tint = 0.18f),
        grade("Vivid & Pop", "cc2_candy_pop", "Candy Pop", "Sweet candy colours for kids.",
            brightness = 0.11f, contrast = -0.02f, saturation = 0.6f, highlights = 0.16f, shadows = 0.08f, warmth = 0.02f, tint = 0.22f),
        grade("Vivid & Pop", "cc2_sports_energy", "Sports Energy", "High-energy sports colour.",
            brightness = 0.03f, contrast = 0.22f, saturation = 0.36f, highlights = 0.04f, shadows = -0.08f, warmth = -0.04f),
        grade("Vivid & Pop", "cc2_anime_colour", "Anime Colour", "Bright anime-style colours.",
            brightness = 0.08f, contrast = 0.12f, saturation = 0.4f, highlights = 0.1f, shadows = 0.02f, warmth = -0.06f, tint = 0.1f),
        grade("Vivid & Pop", "cc2_rainbow_day", "Rainbow Day", "Rainbow-bright happy day.",
            brightness = 0.12f, contrast = 0.02f, saturation = 0.54f, highlights = 0.16f, shadows = 0.08f, warmth = -0.02f, tint = 0.14f),
        // ---- Nature ----
        grade("Nature", "cc2_forest_fresh", "Forest Fresh", "Fresh green forest air.",
            brightness = 0.06f, contrast = 0.04f, saturation = 0.36f, highlights = 0.08f, shadows = 0.06f, warmth = 0.02f, tint = -0.38f),
        grade("Nature", "cc2_garden_bloom", "Garden Bloom", "Blooming garden colours.",
            brightness = 0.07f, contrast = 0.04f, saturation = 0.34f, highlights = 0.1f, shadows = 0.04f, warmth = 0.06f, tint = -0.12f),
        grade("Nature", "cc2_mountain_air", "Mountain Air", "Clear mountain air and blue sky.",
            brightness = 0.06f, contrast = 0.12f, saturation = 0.18f, highlights = 0.06f, warmth = -0.16f, tint = -0.06f),
        grade("Nature", "cc2_river_green", "River Green", "River greens and cool water.",
            brightness = 0.02f, contrast = 0.1f, saturation = 0.2f, highlights = 0.02f, shadows = -0.02f, warmth = -0.18f, tint = -0.24f),
        grade("Nature", "cc2_autumn_walk", "Autumn Walk", "Autumn leaves walk colours.",
            brightness = 0.01f, contrast = 0.1f, saturation = 0.34f, highlights = -0.02f, shadows = -0.04f, warmth = 0.46f, tint = 0.16f),
        grade("Nature", "cc2_spring_bloom", "Spring Bloom", "Spring flowers, pink and fresh.",
            brightness = 0.09f, saturation = 0.3f, highlights = 0.12f, shadows = 0.06f, warmth = 0.08f, tint = 0.14f),
        grade("Nature", "cc2_desert_rose", "Desert Rose", "Desert rose warm earth tones.",
            brightness = 0.06f, contrast = 0.04f, saturation = 0.16f, highlights = 0.08f, shadows = 0.02f, warmth = 0.36f, tint = 0.18f),
        // ---- Food ----
        grade("Food", "cc2_food_fresh", "Food Fresh", "Fresh appetising food colours.",
            brightness = 0.08f, contrast = 0.08f, saturation = 0.3f, highlights = 0.1f, shadows = 0.02f, warmth = 0.16f, tint = -0.04f),
        grade("Food", "cc2_bakery_warm", "Bakery Warm", "Warm bakery bread and cakes.",
            brightness = 0.1f, contrast = -0.04f, saturation = 0.24f, highlights = 0.14f, shadows = 0.02f, warmth = 0.28f, tint = 0.04f),
        grade("Food", "cc2_spice_market", "Spice Market", "Rich spice market colours.",
            brightness = 0.03f, contrast = 0.12f, saturation = 0.38f, highlights = 0.02f, shadows = -0.04f, warmth = 0.26f, tint = 0.14f),
        grade("Food", "cc2_fruit_pop", "Fruit Pop", "Juicy fruit colours that pop.",
            brightness = 0.09f, contrast = 0.06f, saturation = 0.46f, highlights = 0.12f, shadows = 0.02f, warmth = 0.08f, tint = 0.02f),
        grade("Food", "cc2_coffee_house", "Coffee House", "Cozy coffee-house warmth.",
            brightness = 0.04f, contrast = -0.02f, saturation = 0.12f, highlights = 0.06f, shadows = 0.08f, warmth = 0.36f, tint = 0.12f),
        grade("Food", "cc2_street_food", "Street Food", "Street-food night stall glow.",
            brightness = 0.02f, contrast = 0.14f, saturation = 0.32f, highlights = 0.04f, shadows = -0.06f, warmth = 0.24f, tint = 0.08f),
        grade("Food", "cc2_sweet_dessert", "Sweet Dessert", "Sweet dessert pastel colours.",
            brightness = 0.12f, contrast = -0.06f, saturation = 0.22f, highlights = 0.16f, shadows = 0.1f, warmth = 0.14f, tint = 0.16f),
        // ---- Black & White ----
        grade("Black & White", "cc2_bw_classic", "B&W Classic", "Classic black and white.",
            brightness = 0.06f, contrast = 0.08f, saturation = -1.0f, highlights = 0.1f, shadows = 0.04f),
        grade("Black & White", "cc2_bw_soft", "B&W Soft", "Soft gentle black and white.",
            brightness = 0.08f, contrast = -0.1f, saturation = -1.0f, highlights = 0.12f, shadows = 0.14f),
        grade("Black & White", "cc2_bw_hard", "B&W Hard", "Hard contrast black and white.",
            brightness = -0.02f, contrast = 0.42f, saturation = -1.0f, highlights = 0.02f, shadows = -0.24f),
        grade("Black & White", "cc2_bw_warm", "B&W Warm", "Warm-tinted black and white.",
            brightness = 0.04f, contrast = 0.12f, saturation = -0.92f, highlights = 0.06f, shadows = 0.02f, warmth = 0.3f, tint = 0.08f),
        grade("Black & White", "cc2_bw_cool", "B&W Cool", "Cool blue-tinted black and white.",
            brightness = 0.03f, contrast = 0.14f, saturation = -0.92f, highlights = 0.06f, warmth = -0.32f, tint = 0.1f),
        grade("Black & White", "cc2_bw_faded", "B&W Faded", "Faded vintage black and white.",
            brightness = 0.1f, contrast = -0.2f, saturation = -0.88f, highlights = 0.08f, shadows = 0.24f, warmth = 0.06f, tint = 0.02f),
        grade("Black & White", "cc2_bw_street", "B&W Street", "Street photography black and white.",
            contrast = 0.3f, saturation = -0.96f, shadows = -0.14f, warmth = -0.04f, tint = 0.02f)
    )

    /** Group of the original 44 CCs, so the whole CC library browses
     *  by the same plain-language groups. */
    private val legacyGroups: Map<String, String> = mapOf(
        "cc_analog_warm" to "Vintage & Film", "cc_arctic_blue" to "Cool & Fresh",
        "cc_autumn_leaf" to "Nature", "cc_blueprint_mono" to "Black & White",
        "cc_candy_shop" to "Vivid & Pop", "cc_charcoal_soft" to "Black & White",
        "cc_chrome_slide" to "Vivid & Pop", "cc_clinic_clean" to "Bright & Clean",
        "cc_crimson_dusk" to "Warm & Golden", "cc_deep_ocean" to "Moody & Dark",
        "cc_desert_heat" to "Warm & Golden", "cc_dread_hollow" to "Moody & Dark",
        "cc_emerald_reel" to "Nature", "cc_fog_morning" to "Cool & Fresh",
        "cc_forest_deep" to "Nature", "cc_glacier_mint" to "Cool & Fresh",
        "cc_golden_hour" to "Warm & Golden", "cc_golden_noir" to "Moody & Dark",
        "cc_honey_milk" to "Soft & Dreamy", "cc_ink_wash" to "Moody & Dark",
        "cc_jade_garden" to "Nature", "cc_lavender_haze" to "Soft & Dreamy",
        "cc_midnight_teal" to "Moody & Dark", "cc_mocha_cream" to "Soft & Dreamy",
        "cc_mono_slate" to "Black & White", "cc_neon_district" to "Night & Neon",
        "cc_noir" to "Moody & Dark", "cc_nordic_frost" to "Cool & Fresh",
        "cc_olive_film" to "Vintage & Film", "cc_pastel_air" to "Soft & Dreamy",
        "cc_peach_soda" to "Skin & Beauty", "cc_powder_fade" to "Cool & Fresh",
        "cc_rose_quartz" to "Skin & Beauty", "cc_rustic_barn" to "Warm & Golden",
        "cc_sepia_memory" to "Vintage & Film", "cc_silver_screen" to "Black & White",
        "cc_spring_meadow" to "Nature", "cc_studio_softbox" to "Skin & Beauty",
        "cc_sunset_ember" to "Warm & Golden", "cc_ultraviolet" to "Night & Neon",
        "cc_velvet_red" to "Moody & Dark", "cc_vintage_fade" to "Vintage & Film",
        "cc_vivid_pop" to "Vivid & Pop", "cc_western_dust" to "Vintage & Film"
    )

    /** Plain-language group for any CC preset (new, legacy or imported). */
    fun groupOf(preset: MegaPreset): String =
        preset.group.ifBlank { legacyGroups[preset.id] ?: "More Looks" }

    /** Groups present in [ccs], in display order, unknown groups last. */
    fun groupsIn(ccs: List<MegaPreset>): List<String> {
        val present = ccs.map { groupOf(it) }.distinct()
        return groups.filter { it in present } +
            present.filter { it !in groups }.sorted()
    }
}
