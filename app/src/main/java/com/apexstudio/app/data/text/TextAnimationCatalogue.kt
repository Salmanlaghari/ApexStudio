package com.apexstudio.app.data.text

enum class StaggerMode { WHOLE, WORD, CHAR }

data class AnimChoice(
    val intro: String,
    val introMs: Long,
    val outro: String,
    val outroMs: Long,
    val staggerMode: StaggerMode,
    val staggerAmount: Float
)

data class TextAnimPreset(
    val id: String,
    val name: String,
    val category: String,
    val intro: String,
    val introMs: Long,
    val outro: String,
    val outroMs: Long,
    val stagger: StaggerMode,
    val staggerAmount: Float,
    val tags: List<String>,
    val plainHint: String
) {
    fun choice(): AnimChoice = AnimChoice(
        intro = intro,
        introMs = introMs,
        outro = outro,
        outroMs = outroMs,
        staggerMode = stagger,
        staggerAmount = staggerAmount
    )

    fun applyTo(): AnimChoice = choice()
}

object TextAnimationCatalogue {

    private data class CategorySpec(
        val category: String,
        val flavourWord: String,
        val intros: List<String>,
        val outros: List<String>,
        val staggers: List<StaggerMode>,
        val baseIntroMs: Long,
        val baseOutroMs: Long,
        val amountBias: Float,
        val hintPrefix: String,
        val hintSuffix: String
    )

    private val variantWords: List<String> = listOf(
        "Soft", "Quick", "Slow", "Deep", "Light", "Bold",
        "Gentle", "Raw", "Sweet", "Sharp", "Warm", "Quiet"
    )

    private val durationFactors: List<Float> = listOf(
        0.7f, 0.85f, 1.0f, 1.15f, 1.3f, 0.9f,
        1.05f, 0.75f, 1.2f, 0.95f, 1.1f, 0.8f
    )

    private val specs: List<CategorySpec> = listOf(
        CategorySpec(
            category = "Fade & Soft",
            flavourWord = "Velvet",
            intros = listOf("FADE_IN", "BLUR_IN", "FADE_IN", "BLUR_IN"),
            outros = listOf("FADE_OUT", "BLUR_OUT", "FADE_OUT", "NONE"),
            staggers = listOf(StaggerMode.WHOLE, StaggerMode.WORD, StaggerMode.WHOLE, StaggerMode.CHAR),
            baseIntroMs = 900L, baseOutroMs = 700L, amountBias = 0f,
            hintPrefix = "Gently fades in like a soft whisper,",
            hintSuffix = "easy on the eyes and calm to read."
        ),
        CategorySpec(
            category = "Pop & Bounce",
            flavourWord = "Bouncy",
            intros = listOf("POP_SPRING", "BOUNCE", "PULSE", "POP_SPRING"),
            outros = listOf("ZOOM_OUT", "SHRINK", "FADE_OUT", "ZOOM_OUT"),
            staggers = listOf(StaggerMode.WHOLE, StaggerMode.WORD, StaggerMode.CHAR, StaggerMode.WORD),
            baseIntroMs = 700L, baseOutroMs = 550L, amountBias = 0.05f,
            hintPrefix = "Pops in with a cheerful bounce,",
            hintSuffix = "full of energy and hard to miss."
        ),
        CategorySpec(
            category = "Slide In",
            flavourWord = "Gliding",
            intros = listOf("SLIDE_UP", "SLIDE_LEFT", "SLIDE_RIGHT", "SLIDE_UP"),
            outros = listOf("SLIDE_DOWN", "SLIDE_LEFT_OUT", "SLIDE_UP", "FADE_OUT"),
            staggers = listOf(StaggerMode.WHOLE, StaggerMode.WORD, StaggerMode.CHAR, StaggerMode.WORD),
            baseIntroMs = 800L, baseOutroMs = 650L, amountBias = 0f,
            hintPrefix = "Slides smoothly onto the screen,",
            hintSuffix = "like text gliding into place."
        ),
        CategorySpec(
            category = "Type & Reveal",
            flavourWord = "Ticking",
            intros = listOf("TYPEWRITER", "FADE_IN", "TYPEWRITER", "SLIDE_UP"),
            outros = listOf("FADE_OUT", "SHRINK", "BLUR_OUT", "FADE_OUT"),
            staggers = listOf(StaggerMode.CHAR, StaggerMode.WORD, StaggerMode.CHAR, StaggerMode.WORD),
            baseIntroMs = 1200L, baseOutroMs = 600L, amountBias = 0.1f,
            hintPrefix = "Appears letter by letter as if typed,",
            hintSuffix = "great for stories and captions."
        ),
        CategorySpec(
            category = "Zoom & Drop",
            flavourWord = "Zoomy",
            intros = listOf("ZOOM_IN", "DROP_IN", "ZOOM_IN", "DROP_IN"),
            outros = listOf("ZOOM_OUT", "SHRINK", "SLIDE_DOWN", "ZOOM_OUT"),
            staggers = listOf(StaggerMode.WHOLE, StaggerMode.WORD, StaggerMode.WHOLE, StaggerMode.CHAR),
            baseIntroMs = 750L, baseOutroMs = 600L, amountBias = 0f,
            hintPrefix = "Zooms or drops in boldly,",
            hintSuffix = "impossible to ignore for a moment."
        ),
        CategorySpec(
            category = "Sad Song",
            flavourWord = "Misty",
            intros = listOf("FADE_IN", "BLUR_IN", "SLIDE_UP", "FADE_IN"),
            outros = listOf("FADE_OUT", "BLUR_OUT", "FADE_OUT", "SLIDE_DOWN"),
            staggers = listOf(StaggerMode.WHOLE, StaggerMode.WORD, StaggerMode.WHOLE, StaggerMode.WORD),
            baseIntroMs = 1600L, baseOutroMs = 1300L, amountBias = 0f,
            hintPrefix = "Slowly and softly drifts in,",
            hintSuffix = "reflective, tender and emotional."
        ),
        CategorySpec(
            category = "Vlog Energy",
            flavourWord = "Snappy",
            intros = listOf("POP_SPRING", "SLIDE_LEFT", "SLIDE_RIGHT", "BOUNCE"),
            outros = listOf("SLIDE_LEFT_OUT", "ZOOM_OUT", "SLIDE_DOWN", "SHRINK"),
            staggers = listOf(StaggerMode.WORD, StaggerMode.WHOLE, StaggerMode.WORD, StaggerMode.CHAR),
            baseIntroMs = 550L, baseOutroMs = 450L, amountBias = 0.05f,
            hintPrefix = "Snaps in fast and lively,",
            hintSuffix = "perfect for energetic vlog moments."
        ),
        CategorySpec(
            category = "Cinematic",
            flavourWord = "Grand",
            intros = listOf("3D_DEPTH_WARP", "ZOOM_IN", "BLUR_IN", "FADE_IN"),
            outros = listOf("ZOOM_OUT", "FADE_OUT", "BLUR_OUT", "SLIDE_DOWN"),
            staggers = listOf(StaggerMode.WHOLE, StaggerMode.WORD, StaggerMode.WHOLE, StaggerMode.WORD),
            baseIntroMs = 1400L, baseOutroMs = 1100L, amountBias = 0f,
            hintPrefix = "Arrives with dramatic depth,",
            hintSuffix = "like a title in a big film scene."
        ),
        CategorySpec(
            category = "Neon Night",
            flavourWord = "Electric",
            intros = listOf("PULSE", "BLUR_IN", "ZOOM_IN", "POP_SPRING"),
            outros = listOf("BLUR_OUT", "ZOOM_OUT", "FADE_OUT", "SHRINK"),
            staggers = listOf(StaggerMode.WORD, StaggerMode.CHAR, StaggerMode.WHOLE, StaggerMode.WORD),
            baseIntroMs = 850L, baseOutroMs = 700L, amountBias = 0.1f,
            hintPrefix = "Glows and pulses into view,",
            hintSuffix = "bright and electric like night lights."
        ),
        CategorySpec(
            category = "Clean Minimal",
            flavourWord = "Pure",
            intros = listOf("FADE_IN", "SLIDE_UP", "NONE", "FADE_IN"),
            outros = listOf("FADE_OUT", "NONE", "FADE_OUT", "SLIDE_DOWN"),
            staggers = listOf(StaggerMode.WHOLE, StaggerMode.WORD, StaggerMode.WHOLE, StaggerMode.WHOLE),
            baseIntroMs = 600L, baseOutroMs = 500L, amountBias = 0f,
            hintPrefix = "Appears simply and neatly,",
            hintSuffix = "nothing busy, just clean and clear."
        ),
        CategorySpec(
            category = "Word by Word",
            flavourWord = "Steady",
            intros = listOf("SLIDE_UP", "FADE_IN", "POP_SPRING", "TYPEWRITER"),
            outros = listOf("FADE_OUT", "SLIDE_DOWN", "ZOOM_OUT", "SHRINK"),
            staggers = listOf(StaggerMode.WORD, StaggerMode.WORD, StaggerMode.WORD, StaggerMode.WORD),
            baseIntroMs = 1100L, baseOutroMs = 650L, amountBias = 0.3f,
            hintPrefix = "Reveals one word at a time,",
            hintSuffix = "so every word gets its moment."
        ),
        CategorySpec(
            category = "Letter Play",
            flavourWord = "Playful",
            intros = listOf("TYPEWRITER", "BOUNCE", "DROP_IN", "SLIDE_BOUNCE"),
            outros = listOf("SHRINK", "ZOOM_OUT", "SLIDE_DOWN", "FADE_OUT"),
            staggers = listOf(StaggerMode.CHAR, StaggerMode.CHAR, StaggerMode.CHAR, StaggerMode.CHAR),
            baseIntroMs = 1000L, baseOutroMs = 600L, amountBias = 0.25f,
            hintPrefix = "Plays letter by letter with fun,",
            hintSuffix = "each letter dancing in on its own."
        )
    )

    val categories: List<String> = specs.map { it.category }

    val presets: List<TextAnimPreset> = buildPresets()

    private fun buildPresets(): List<TextAnimPreset> {
        val out = mutableListOf<TextAnimPreset>()
        for (spec in specs) {
            for (variantIndex in variantWords.indices) {
                val variantWord = variantWords[variantIndex]
                val intro = spec.intros[variantIndex % spec.intros.size]
                val outro = spec.outros[(variantIndex + 1) % spec.outros.size]
                val stagger = spec.staggers[variantIndex % spec.staggers.size]
                val introFactor = durationFactors[variantIndex % durationFactors.size]
                val outroFactor = durationFactors[(variantIndex + 5) % durationFactors.size]
                val introMs = if (intro == "NONE") (spec.baseIntroMs * introFactor).toLong() else (spec.baseIntroMs * introFactor).toLong()
                val outroMs = if (outro == "NONE") 0L else (spec.baseOutroMs * outroFactor).toLong()
                val staggerAmount = if (stagger == StaggerMode.WHOLE) {
                    0f
                } else {
                    (0.25f + (variantIndex % 4) * 0.15f + spec.amountBias).coerceIn(0.1f, 0.9f)
                }
                val name = "${spec.flavourWord} $variantWord"
                val id = "${spec.flavourWord.lowercase()}-${variantWord.lowercase()}"
                val tags = listOf(
                    spec.category.lowercase(),
                    spec.flavourWord.lowercase(),
                    variantWord.lowercase(),
                    intro.lowercase(),
                    outro.lowercase(),
                    stagger.name.lowercase()
                ).distinct()
                val plainHint = "${spec.hintPrefix} ${variantWord.lowercase()} style - ${spec.hintSuffix}"
                out.add(
                    TextAnimPreset(
                        id = id,
                        name = name,
                        category = spec.category,
                        intro = intro,
                        introMs = introMs,
                        outro = outro,
                        outroMs = outroMs,
                        stagger = stagger,
                        staggerAmount = staggerAmount,
                        tags = tags,
                        plainHint = plainHint
                    )
                )
            }
        }
        return out.toList()
    }

    fun byCategory(cat: String): List<TextAnimPreset> {
        val query = cat.trim()
        return presets.filter { it.category.equals(query, ignoreCase = true) }
    }

    fun search(query: String): List<TextAnimPreset> {
        val q = query.trim()
        if (q.isEmpty()) return presets
        val lower = q.lowercase()
        return presets.filter { preset ->
            preset.name.contains(lower, ignoreCase = true) ||
                preset.category.contains(lower, ignoreCase = true) ||
                preset.plainHint.contains(lower, ignoreCase = true) ||
                preset.intro.contains(lower, ignoreCase = true) ||
                preset.outro.contains(lower, ignoreCase = true) ||
                preset.tags.any { it.contains(lower, ignoreCase = true) }
        }
    }

    fun countsByCategory(): Map<String, Int> {
        return presets.groupingBy { it.category }.eachCount()
    }

    fun find(id: String): TextAnimPreset? {
        val query = id.trim()
        return presets.firstOrNull { it.id.equals(query, ignoreCase = true) }
    }
}

object TextStaggerMath {

    fun unitProgress(globalP: Float, index: Int, count: Int, amount: Float): Float {
        if (count <= 0) return 0f
        val p = globalP.coerceIn(0f, 1f)
        if (count == 1) {
            return easeOutCubic(p)
        }
        val a = amount.coerceIn(0f, 1f)
        val idx = index.coerceIn(0, count - 1)
        val start = idx.toFloat() / count.toFloat() * a
        val window = 1f - a * (count - 1).toFloat() / count.toFloat()
        if (window <= 0f) {
            return if (p >= start) 1f else 0f
        }
        val raw = ((p - start) / window).coerceIn(0f, 1f)
        return easeOutCubic(raw)
    }

    fun wordRanges(text: String): List<IntRange> {
        val result = mutableListOf<IntRange>()
        var i = 0
        val length = text.length
        while (i < length) {
            while (i < length && text[i].isWhitespace()) {
                i++
            }
            if (i >= length) break
            val start = i
            while (i < length && !text[i].isWhitespace()) {
                i++
            }
            val endInclusive = i - 1
            if (endInclusive >= start) {
                result.add(start..endInclusive)
            }
        }
        return result
    }

    /** Grapheme-cluster ranges (emoji/combining safe) for CHAR stagger. */
    fun charRanges(text: String): List<IntRange> {
        val it = java.text.BreakIterator.getCharacterInstance()
        it.setText(text)
        val out = mutableListOf<IntRange>()
        var start = it.first()
        var end = it.next()
        while (end != java.text.BreakIterator.DONE) {
            if (end > start) out.add(start..end - 1)
            start = end; end = it.next()
        }
        return out
    }

    fun visibleUnits(globalP: Float, count: Int, amount: Float): Int {
        if (count <= 0) return 0
        var visible = 0
        for (index in 0 until count) {
            if (unitProgress(globalP, index, count, amount) > 0f) {
                visible++
            }
        }
        return visible
    }

    private fun easeOutCubic(x: Float): Float {
        val clamped = x.coerceIn(0f, 1f)
        val inverted = 1f - clamped
        return 1f - inverted * inverted * inverted
    }
}
