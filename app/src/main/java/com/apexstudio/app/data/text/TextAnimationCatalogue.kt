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

    val categories: List<String> = listOf("AE Kinetic", "AE 3D Titles", "AE Cinematic Pro", "AE Neon Pulse", "AE Elegant") + specs.map { it.category }

    val presets: List<TextAnimPreset> = aePresets() + buildPresets()

    private fun aePresets(): List<TextAnimPreset> = listOf(
        TextAnimPreset(id = "ae-kinetic-pop-burst", name = "Pop Burst", category = "AE Kinetic", intro = "POP_SPRING", introMs = 550, outro = "FADE_OUT", outroMs = 450, stagger = StaggerMode.WORD, staggerAmount = 0.5f, tags = listOf("ae", "kinetic", "pop", "energy"), plainHint = "Har lafz zor se pop hota hai - vlog title ke liye best"),
        TextAnimPreset(id = "ae-kinetic-slam-words", name = "Slam Words", category = "AE Kinetic", intro = "DROP_IN", introMs = 650, outro = "SHRINK", outroMs = 500, stagger = StaggerMode.WORD, staggerAmount = 0.6f, tags = listOf("ae", "kinetic", "slam", "drop"), plainHint = "Lafz upar se gir kar slam hote hain - taiza style title ke liye"),
        TextAnimPreset(id = "ae-kinetic-left-strike", name = "Left Strike", category = "AE Kinetic", intro = "SLIDE_LEFT", introMs = 500, outro = "SLIDE_LEFT_OUT", outroMs = 450, stagger = StaggerMode.WORD, staggerAmount = 0.4f, tags = listOf("ae", "kinetic", "slide", "fast"), plainHint = "Tez raftaar se lafz left se aate hain - short video hook ke liye"),
        TextAnimPreset(id = "ae-kinetic-bounce-letters", name = "Bounce Letters", category = "AE Kinetic", intro = "BOUNCE", introMs = 750, outro = "FADE_OUT", outroMs = 500, stagger = StaggerMode.CHAR, staggerAmount = 0.5f, tags = listOf("ae", "kinetic", "bounce", "letters"), plainHint = "Har letter uchalta hai - mazaah aur kids video ke liye best"),
        TextAnimPreset(id = "ae-kinetic-zoom-punch", name = "Zoom Punch", category = "AE Kinetic", intro = "ZOOM_IN", introMs = 600, outro = "ZOOM_OUT", outroMs = 500, stagger = StaggerMode.WHOLE, staggerAmount = 0f, tags = listOf("ae", "kinetic", "zoom", "punch"), plainHint = "Poora title achanak zoom hota hai - strong start ke liye"),
        TextAnimPreset(id = "ae-kinetic-slide-up-rush", name = "Slide Up Rush", category = "AE Kinetic", intro = "SLIDE_UP", introMs = 700, outro = "BLUR_OUT", outroMs = 550, stagger = StaggerMode.CHAR, staggerAmount = 0.4f, tags = listOf("ae", "kinetic", "slide", "up"), plainHint = "Letters neeche se tez upar aate hain - energetic intro ke liye"),
        TextAnimPreset(id = "ae-kinetic-pop-letters", name = "Pop Letters", category = "AE Kinetic", intro = "POP", introMs = 450, outro = "NONE", outroMs = 450, stagger = StaggerMode.CHAR, staggerAmount = 0.7f, tags = listOf("ae", "kinetic", "pop", "letters"), plainHint = "Har letter chhota sa pop karta hai - title ko zinda look deta hai"),
        TextAnimPreset(id = "ae-kinetic-right-rush", name = "Right Rush", category = "AE Kinetic", intro = "SLIDE_RIGHT", introMs = 650, outro = "FADE_OUT", outroMs = 600, stagger = StaggerMode.WORD, staggerAmount = 0.3f, tags = listOf("ae", "kinetic", "slide", "right"), plainHint = "Lafz right side se tez aate hain - speed wala title chahiye to ye lo"),
        TextAnimPreset(id = "ae-3d-flip-title", name = "3D Flip Title", category = "AE 3D Titles", intro = "3D_FLIP_X", introMs = 900, outro = "FADE_OUT", outroMs = 600, stagger = StaggerMode.WHOLE, staggerAmount = 0f, tags = listOf("ae", "3d", "titles", "flip"), plainHint = "Title 3D mein palat kar saamne aata hai - film jaisa look"),
        TextAnimPreset(id = "ae-3d-rotate-words", name = "3D Rotate Words", category = "AE 3D Titles", intro = "3D_ROTATE_Y", introMs = 1000, outro = "BLUR_OUT", outroMs = 700, stagger = StaggerMode.WORD, staggerAmount = 0.5f, tags = listOf("ae", "3d", "titles", "rotate"), plainHint = "Har lafz ghum kar seedha hota hai - premium 3D title ke liye"),
        TextAnimPreset(id = "ae-3d-tumble-letters", name = "3D Tumble Letters", category = "AE 3D Titles", intro = "3D_TUMBLE", introMs = 1100, outro = "SHRINK", outroMs = 600, stagger = StaggerMode.CHAR, staggerAmount = 0.5f, tags = listOf("ae", "3d", "titles", "tumble"), plainHint = "Letters ulta pulta ghum kar aate hain - aankh khinchne wala style"),
        TextAnimPreset(id = "ae-3d-swing-title", name = "3D Swing Title", category = "AE 3D Titles", intro = "3D_SWING", introMs = 950, outro = "ZOOM_OUT", outroMs = 650, stagger = StaggerMode.WORD, staggerAmount = 0.4f, tags = listOf("ae", "3d", "titles", "swing"), plainHint = "Title jhoole ki tarah swing hota hai - fun aur 3D dono feel"),
        TextAnimPreset(id = "ae-3d-isometric-letters", name = "3D Isometric Letters", category = "AE 3D Titles", intro = "3D_ISOMETRIC", introMs = 1050, outro = "FADE_OUT", outroMs = 700, stagger = StaggerMode.CHAR, staggerAmount = 0.6f, tags = listOf("ae", "3d", "titles", "isometric"), plainHint = "Letters kone se seedhe hote hain - modern gaming style title"),
        TextAnimPreset(id = "ae-3d-depth-warp-title", name = "3D Depth Warp", category = "AE 3D Titles", intro = "3D_DEPTH_WARP", introMs = 1200, outro = "BLUR_OUT", outroMs = 800, stagger = StaggerMode.WHOLE, staggerAmount = 0f, tags = listOf("ae", "3d", "titles", "depth", "warp"), plainHint = "Andar gehrai se title bahar aata hai - bara aur powerful look"),
        TextAnimPreset(id = "ae-3d-flip-letters", name = "3D Flip Letters", category = "AE 3D Titles", intro = "3D_FLIP_X", introMs = 850, outro = "SLIDE_LEFT_OUT", outroMs = 600, stagger = StaggerMode.CHAR, staggerAmount = 0.4f, tags = listOf("ae", "3d", "titles", "flip", "letters"), plainHint = "Har letter alag palat kar aata hai - naam aur channel title ke liye"),
        TextAnimPreset(id = "ae-3d-tumble-words", name = "3D Tumble Words", category = "AE 3D Titles", intro = "3D_TUMBLE", introMs = 1000, outro = "NONE", outroMs = 600, stagger = StaggerMode.WORD, staggerAmount = 0.7f, tags = listOf("ae", "3d", "titles", "tumble", "words"), plainHint = "Lafz ghum te hue aate hain - music video title ke liye best"),
        TextAnimPreset(id = "ae-cinematic-blur-dream", name = "Cinematic Blur Dream", category = "AE Cinematic Pro", intro = "BLUR_IN", introMs = 1600, outro = "FADE_OUT", outroMs = 1200, stagger = StaggerMode.WHOLE, staggerAmount = 0f, tags = listOf("ae", "cinematic", "pro", "blur"), plainHint = "Dhundla title saaf hota jata hai - film jaisa slow aur soft look"),
        TextAnimPreset(id = "ae-cinematic-slow-zoom", name = "Cinematic Slow Zoom", category = "AE Cinematic Pro", intro = "ZOOM_IN", introMs = 1800, outro = "FADE_OUT", outroMs = 1400, stagger = StaggerMode.WHOLE, staggerAmount = 0f, tags = listOf("ae", "cinematic", "pro", "zoom"), plainHint = "Title dheere dheere bara hota hai - movie trailer wala feel"),
        TextAnimPreset(id = "ae-cinematic-fade-words", name = "Cinematic Fade Words", category = "AE Cinematic Pro", intro = "FADE_IN", introMs = 2000, outro = "BLUR_OUT", outroMs = 1500, stagger = StaggerMode.WORD, staggerAmount = 0.8f, tags = listOf("ae", "cinematic", "pro", "fade"), plainHint = "Har lafz naram roshni mein saamne aata hai - story title ke liye"),
        TextAnimPreset(id = "ae-cinematic-rise-title", name = "Cinematic Rise Title", category = "AE Cinematic Pro", intro = "SLIDE_UP", introMs = 1400, outro = "FADE_OUT", outroMs = 1200, stagger = StaggerMode.WORD, staggerAmount = 0.5f, tags = listOf("ae", "cinematic", "pro", "rise"), plainHint = "Title aahista upar uthta hai - shaandaar aur pur-sukoon look"),
        TextAnimPreset(id = "ae-cinematic-depth-title", name = "Cinematic Depth Title", category = "AE Cinematic Pro", intro = "3D_DEPTH_WARP", introMs = 1700, outro = "BLUR_OUT", outroMs = 1300, stagger = StaggerMode.WHOLE, staggerAmount = 0f, tags = listOf("ae", "cinematic", "pro", "depth"), plainHint = "Gehrai se nikal kar title saamne aata hai - bara cinematic moment"),
        TextAnimPreset(id = "ae-cinematic-blur-letters", name = "Cinematic Blur Letters", category = "AE Cinematic Pro", intro = "BLUR_IN", introMs = 1500, outro = "SLIDE_LEFT_OUT", outroMs = 1200, stagger = StaggerMode.CHAR, staggerAmount = 0.6f, tags = listOf("ae", "cinematic", "pro", "blur", "letters"), plainHint = "Har letter dhund se saaf hota hai - sad song title ke liye khoobsurat"),
        TextAnimPreset(id = "ae-cinematic-grand-zoom", name = "Cinematic Grand Zoom", category = "AE Cinematic Pro", intro = "ZOOM_IN", introMs = 1900, outro = "SHRINK", outroMs = 1400, stagger = StaggerMode.WORD, staggerAmount = 0.4f, tags = listOf("ae", "cinematic", "pro", "zoom", "grand"), plainHint = "Lafz bara hote hue aate hain - naam ko hero bana deta hai"),
        TextAnimPreset(id = "ae-cinematic-soft-fade", name = "Cinematic Soft Fade", category = "AE Cinematic Pro", intro = "FADE_IN", introMs = 1300, outro = "NONE", outroMs = 1200, stagger = StaggerMode.CHAR, staggerAmount = 0.3f, tags = listOf("ae", "cinematic", "pro", "soft", "fade"), plainHint = "Naram fade ke saath letters aate hain - poetry video ke liye perfect"),
        TextAnimPreset(id = "ae-neon-pulse-glow", name = "Neon Pulse Glow", category = "AE Neon Pulse", intro = "PULSE", introMs = 800, outro = "BLUR_OUT", outroMs = 600, stagger = StaggerMode.WHOLE, staggerAmount = 0f, tags = listOf("ae", "neon", "pulse", "glow"), plainHint = "Neon light ki tarah title chamakta hai - raat wale video ke liye"),
        TextAnimPreset(id = "ae-neon-blur-letters", name = "Neon Blur Letters", category = "AE Neon Pulse", intro = "BLUR_IN", introMs = 900, outro = "PULSE", outroMs = 700, stagger = StaggerMode.CHAR, staggerAmount = 0.6f, tags = listOf("ae", "neon", "pulse", "blur"), plainHint = "Dhudla neon saaf hota hai aur chamakta hai - stylish night look"),
        TextAnimPreset(id = "ae-neon-zoom-words", name = "Neon Zoom Words", category = "AE Neon Pulse", intro = "ZOOM_IN", introMs = 750, outro = "FADE_OUT", outroMs = 600, stagger = StaggerMode.WORD, staggerAmount = 0.5f, tags = listOf("ae", "neon", "pulse", "zoom"), plainHint = "Lafz zoom hote hue neon glow ke saath aate hain - music title best"),
        TextAnimPreset(id = "ae-neon-pop-spark", name = "Neon Pop Spark", category = "AE Neon Pulse", intro = "POP_SPRING", introMs = 650, outro = "BLUR_OUT", outroMs = 550, stagger = StaggerMode.CHAR, staggerAmount = 0.7f, tags = listOf("ae", "neon", "pulse", "pop"), plainHint = "Chhote letters pop kar ke jalte hain - disco aur neon theme ke liye"),
        TextAnimPreset(id = "ae-neon-pulse-words", name = "Neon Pulse Words", category = "AE Neon Pulse", intro = "PULSE", introMs = 1000, outro = "ZOOM_OUT", outroMs = 700, stagger = StaggerMode.WORD, staggerAmount = 0.4f, tags = listOf("ae", "neon", "pulse", "words"), plainHint = "Har lafz beat ki tarah pulse karta hai - gaane ke title ke saath match"),
        TextAnimPreset(id = "ae-neon-blur-words", name = "Neon Blur Words", category = "AE Neon Pulse", intro = "BLUR_IN", introMs = 700, outro = "NONE", outroMs = 600, stagger = StaggerMode.WORD, staggerAmount = 0.6f, tags = listOf("ae", "neon", "pulse", "blur", "words"), plainHint = "Neon dhund se lafz saaf hote hain - raat ki city wala style"),
        TextAnimPreset(id = "ae-neon-zoom-letters", name = "Neon Zoom Letters", category = "AE Neon Pulse", intro = "ZOOM_IN", introMs = 900, outro = "BLUR_OUT", outroMs = 700, stagger = StaggerMode.CHAR, staggerAmount = 0.5f, tags = listOf("ae", "neon", "pulse", "zoom", "letters"), plainHint = "Har letter bara hota hua chamakta hai - aankh khinchne wala neon title"),
        TextAnimPreset(id = "ae-neon-night-pulse", name = "Neon Night Pulse", category = "AE Neon Pulse", intro = "PULSE", introMs = 750, outro = "SHRINK", outroMs = 600, stagger = StaggerMode.WHOLE, staggerAmount = 0f, tags = listOf("ae", "neon", "pulse", "night"), plainHint = "Poora title raat ki neon ki tarah pulse karta hai - simple aur strong"),
        TextAnimPreset(id = "ae-elegant-soft-fade", name = "Elegant Soft Fade", category = "AE Elegant", intro = "FADE_IN", introMs = 1400, outro = "FADE_OUT", outroMs = 1000, stagger = StaggerMode.WHOLE, staggerAmount = 0f, tags = listOf("ae", "elegant", "soft", "fade"), plainHint = "Title naram roshni mein aata hai - sad song aur poetry ke liye"),
        TextAnimPreset(id = "ae-elegant-rise-letters", name = "Elegant Rise Letters", category = "AE Elegant", intro = "SLIDE_UP", introMs = 1200, outro = "BLUR_OUT", outroMs = 900, stagger = StaggerMode.CHAR, staggerAmount = 0.8f, tags = listOf("ae", "elegant", "soft", "rise"), plainHint = "Letters aahista upar aate hain - dil ko sukoon dene wala style"),
        TextAnimPreset(id = "ae-elegant-fade-words", name = "Elegant Fade Words", category = "AE Elegant", intro = "FADE_IN", introMs = 1600, outro = "BLUR_OUT", outroMs = 1100, stagger = StaggerMode.WORD, staggerAmount = 0.7f, tags = listOf("ae", "elegant", "fade", "words"), plainHint = "Har lafz dheere dheere saamne aata hai - shayari video ke liye best"),
        TextAnimPreset(id = "ae-elegant-gentle-drop", name = "Elegant Gentle Drop", category = "AE Elegant", intro = "SLIDE_DOWN", introMs = 1300, outro = "FADE_OUT", outroMs = 1000, stagger = StaggerMode.WORD, staggerAmount = 0.5f, tags = listOf("ae", "elegant", "soft", "drop"), plainHint = "Title naram tareeqe se neeche aata hai - emotional gaane ke liye"),
        TextAnimPreset(id = "ae-elegant-blur-reveal", name = "Elegant Blur Reveal", category = "AE Elegant", intro = "BLUR_IN", introMs = 1500, outro = "FADE_OUT", outroMs = 1200, stagger = StaggerMode.CHAR, staggerAmount = 0.6f, tags = listOf("ae", "elegant", "blur", "reveal"), plainHint = "Dhund se letters saaf hote hain - khwab jaisa soft look deta hai"),
        TextAnimPreset(id = "ae-elegant-typewriter-poem", name = "Elegant Typewriter Poem", category = "AE Elegant", intro = "TYPEWRITER", introMs = 1600, outro = "FADE_OUT", outroMs = 900, stagger = StaggerMode.CHAR, staggerAmount = 0.6f, tags = listOf("ae", "elegant", "typewriter", "poem"), plainHint = "Title type hota hua aata hai - poetry aur purani yaadon ke liye"),
        TextAnimPreset(id = "ae-elegant-quiet-fade", name = "Elegant Quiet Fade", category = "AE Elegant", intro = "FADE_IN", introMs = 1100, outro = "NONE", outroMs = 800, stagger = StaggerMode.WHOLE, staggerAmount = 0f, tags = listOf("ae", "elegant", "quiet", "fade"), plainHint = "Bina shor ke title saamne aata hai - dil chu lene wala simple style"),
        TextAnimPreset(id = "ae-elegant-slow-slide-away", name = "Elegant Slow Slide Away", category = "AE Elegant", intro = "SLIDE_UP", introMs = 1400, outro = "SLIDE_LEFT_OUT", outromsSafePlaceholder = 0, outroMs = 1000, stagger = StaggerMode.WORD, staggerAmount = 0.3f, tags = listOf("ae", "elegant", "slide", "soft"), plainHint = "Lafz aahista aate aur aahista jate hain - sad ending ke liye perfect")
    )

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
