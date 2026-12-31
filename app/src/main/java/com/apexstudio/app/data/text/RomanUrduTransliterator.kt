package com.apexstudio.app.data.text

import com.apexstudio.app.domain.model.TextOverlay
import com.apexstudio.app.domain.model.TextOverlayKaraoke

/**
 * Deterministic Urdu & Sindhi to Roman Urdu script transliterator with 1:1 word mapping.
 *
 * Provides natural conversational Roman Urdu for poetry, song lyrics, and speech subtitles.
 * Every word in the source Urdu text corresponds to exactly one token in the transliterated
 * text, so word-level karaoke timing and highlight offsets can be mapped losslessly between
 * Nastaliq script and Roman Urdu.
 */
object RomanUrduTransliterator {

    private val WORD_DICTIONARY: Map<String, String> = mapOf(
        // Common pronouns & prepositions
        "میں" to "main",
        "ہے" to "hai",
        "ہیں" to "hain",
        "ہو" to "ho",
        "ہوں" to "hoon",
        "تھا" to "tha",
        "تھی" to "thi",
        "تھے" to "the",
        "اور" to "aur",
        "کہ" to "keh",
        "کیا" to "kya",
        "کیوں" to "kyun",
        "کیسے" to "kaise",
        "کب" to "kab",
        "کہاں" to "kahan",
        "کون" to "kaun",
        "یہ" to "yeh",
        "وہ" to "woh",
        "اس" to "is",
        "ان" to "un",
        "سے" to "se",
        "کو" to "ko",
        "کا" to "ka",
        "کی" to "ki",
        "کے" to "ke",
        "پر" to "par",
        "پہ" to "peh",
        "تک" to "tak",
        "بھی" to "bhi",
        "تو" to "to",
        "نہیں" to "nahin",
        "نہ" to "na",
        "مت" to "mat",

        // People & relations
        "تم" to "tum",
        "آپ" to "aap",
        "ہم" to "hum",
        "میرا" to "mera",
        "میری" to "meri",
        "میرے" to "mere",
        "تیرا" to "tera",
        "تیری" to "teri",
        "تیرے" to "tere",
        "ہمارا" to "hamara",
        "ہماری" to "hamari",
        "ہمارے" to "hamare",
        "اپنا" to "apna",
        "اپنی" to "apni",
        "اپنے" to "apne",
        "یار" to "yaar",
        "دوست" to "dost",
        "جان" to "jaan",
        "صنم" to "sanam",
        "محبوب" to "mehboob",

        // Emotion, romance & poetry
        "زندگی" to "zindagi",
        "محبت" to "mohabbat",
        "عشق" to "ishq",
        "پیار" to "pyar",
        "دل" to "dil",
        "سفر" to "safar",
        "یاد" to "yaad",
        "یادیں" to "yaadein",
        "بات" to "baat",
        "باتیں" to "baatein",
        "رات" to "raat",
        "دن" to "din",
        "شام" to "shaam",
        "صبح" to "subah",
        "خواب" to "khawab",
        "آنکھیں" to "aankhein",
        "نظر" to "nazar",
        "دیدار" to "deedar",
        "درد" to "dard",
        "غم" to "gham",
        "خوشی" to "khushi",
        "ہنسی" to "hansi",
        "رونا" to "rona",
        "آنسو" to "aansoo",
        "جدائی" to "judai",
        "تنہائی" to "tanhai",
        "وفا" to "wafa",
        "بےوفا" to "bewafa",

        // Music & nature
        "گانا" to "gana",
        "گیت" to "geet",
        "شاعری" to "shairi",
        "نغمہ" to "naghma",
        "آواز" to "awaaz",
        "ہوا" to "hawa",
        "بارش" to "baarish",
        "بادل" to "baadal",
        "چاند" to "chaand",
        "تارے" to "taare",
        "سورج" to "sooraj",
        "روشنی" to "roshni",
        "پھول" to "phool",
        "رنگ" to "rang",
        "خوشبو" to "khushboo",
        "خوبصورت" to "khoobsurat",
        "پیارا" to "pyara",
        "پیاری" to "pyari",

        // Numbers & modifiers
        "ایک" to "aik",
        "دو" to "do",
        "تین" to "teen",
        "چار" to "char",
        "پانچ" to "paanch",
        "بہت" to "bohat",
        "زیادہ" to "zyada",
        "کم" to "kam",
        "تھوڑا" to "thora",
        "اچھا" to "acha",
        "اچھی" to "achi",
        "اچھے" to "ache",
        "برا" to "bura",
        "بڑا" to "bara",
        "بڑی" to "bari",
        "چھوٹا" to "chhota",
        "ہر" to "har",
        "سب" to "sab",
        "کوئی" to "koi",
        "کچھ" to "kuch",
        "نیا" to "naya",
        "نئی" to "nayi",
        "نئے" to "naye",
        "پرانا" to "purana",
        "صرف" to "sirf",
        "بس" to "bas",

        // Greetings & conversational
        "سلام" to "salam",
        "السلام" to "assalam",
        "علیکم" to "alaikum",
        "شکریہ" to "shukriya",
        "خدا" to "khuda",
        "حافظ" to "hafiz",
        "انشاءاللہ" to "inshallah",
        "ماشاءاللہ" to "mashallah",
        "الحمدللہ" to "alhamdulillah",
        "جی" to "jee",
        "ہاں" to "haan",
        "ٹھیک" to "theek",
        "ضرور" to "zaroor",
        "دوبارہ" to "dobara",
        "ہمیشہ" to "hamesha",
        "کبھی" to "kabhi",
        "دیکھیں" to "dekhein",
        "زندہ" to "zinda",
        "پاکستان" to "pakistan",
    )

    private val URDU_CHAR_MAP: Map<Char, String> = mapOf(
        'آ' to "aa",
        'ا' to "a",
        'ب' to "b",
        'پ' to "p",
        'ت' to "t",
        'ٹ' to "t",
        'ث' to "s",
        'ج' to "j",
        'چ' to "ch",
        'ح' to "h",
        'خ' to "kh",
        'د' to "d",
        'ڈ' to "d",
        'ذ' to "z",
        'ر' to "r",
        'ڑ' to "r",
        'ز' to "z",
        'ژ' to "zh",
        'س' to "s",
        'ش' to "sh",
        'ص' to "s",
        'ض' to "z",
        'ط' to "t",
        'ظ' to "z",
        'ع' to "a",
        'غ' to "gh",
        'ف' to "f",
        'ق' to "q",
        'ک' to "k",
        'گ' to "g",
        'ل' to "l",
        'م' to "m",
        'ن' to "n",
        'ں' to "n",
        'و' to "o",
        'ہ' to "h",
        'ھ' to "h",
        'ی' to "i",
        'ے' to "e",
        'ء' to "",
        'ئ' to "i",
        'ۃ' to "h",
        'ۂ' to "h",
    )

    private val SINDHI_CHAR_MAP: Map<Char, String> = mapOf(
        // Sindhi extensions
        'ٻ' to "bb",
        'ڄ' to "jj",
        'ڃ' to "ny",
        'ڏ' to "dd",
        'ڌ' to "dh",
        'ڊ' to "d",
        'ڍ' to "dh",
        'ڙ' to "r",
        'ڦ' to "ph",
        'ڪ' to "k",
        'ڳ' to "gg",
        'ڱ' to "ng",
        'ڻ' to "n",
        'ٿ' to "th",
        'ٺ' to "th",
        'ٽ' to "t",
        'پ' to "p",
    )

    private val DEVANAGARI_CHAR_MAP: Map<Char, String> = mapOf(
        // Devanagari (Hindi) transliteration
        'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "ee", 'उ' to "u", 'ऊ' to "oo",
        'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au", 'क' to "k", 'ख' to "kh",
        'ग' to "g", 'घ' to "gh", 'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n", 'त' to "t",
        'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n", 'प' to "p", 'फ' to "ph",
        'ब' to "b", 'भ' to "bh", 'म' to "m", 'य' to "y", 'र' to "r", 'ल' to "l",
        'व' to "v", 'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h",
        'ा' to "a", 'ि' to "i", 'ी' to "ee", 'ु' to "u", 'ू' to "oo",
        'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au", '्' to "", 'ं' to "n",
    )

    private val CHAR_MAP: Map<Char, String> =
        URDU_CHAR_MAP + SINDHI_CHAR_MAP + DEVANAGARI_CHAR_MAP

    /** Transliterates a single word. Punctuation at boundaries is preserved. */
    fun transliterateWord(word: String): String {
        if (word.isBlank()) return word
        // Separate leading/trailing punctuation
        var prefix = ""
        var suffix = ""
        var core = word
        while (core.isNotEmpty() && !isLetterOrMark(core.first())) {
            prefix += core.first()
            core = core.substring(1)
        }
        while (core.isNotEmpty() && !isLetterOrMark(core.last())) {
            suffix = core.last() + suffix
            core = core.substring(0, core.length - 1)
        }
        if (core.isEmpty()) return word

        // Check dictionary first
        val dictMatch = WORD_DICTIONARY[core]
        val transliteratedCore = if (dictMatch != null) {
            dictMatch
        } else {
            // Fallback: character-by-character mapping
            buildString {
                for (ch in core) {
                    append(CHAR_MAP[ch] ?: ch.toString())
                }
            }
        }
        return prefix + transliteratedCore + suffix
    }

    private fun isLetterOrMark(ch: Char): Boolean {
        val type = Character.getType(ch)
        return type == Character.UPPERCASE_LETTER.toInt() ||
            type == Character.LOWERCASE_LETTER.toInt() ||
            type == Character.OTHER_LETTER.toInt() ||
            type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.COMBINING_SPACING_MARK.toInt()
    }

    /**
     * Transliterates a full sentence or multi-line text into Roman Urdu.
     * Preserves whitespace and punctuation structure.
     */
    fun transliterate(text: String): String {
        if (text.isBlank()) return text
        val lines = text.split('\n')
        return lines.joinToString("\n") { line ->
            val tokens = line.split(Regex("(?<=\\s)|(?=\\s)"))
            tokens.joinToString("") { token ->
                if (token.isBlank()) token else transliterateWord(token)
            }
        }
    }

    /** Reverse dictionary (Roman -> Urdu) built from the Urdu dictionary. */
    private val REVERSE_WORD_DICTIONARY: Map<String, String> =
        WORD_DICTIONARY.entries.associate { (urdu, roman) -> roman.lowercase() to urdu }

    /** Roman -> Urdu sequences used only by reverse transliteration. */
    private val REVERSE_URDU_OVERRIDES: List<Pair<String, String>> = listOf(
        "chh" to "چھ",
        "th" to "تھ",
        "ph" to "پھ",
        "bh" to "بھ",
        "kh" to "کھ",
        "gh" to "گھ",
        "dh" to "دھ",
        "jh" to "جھ",
        "dd" to "ڈ",
        "ny" to "ن",
        "ng" to "نگ",
        "bb" to "ب",
        "jj" to "ج",
        "ee" to "ی",
        "oo" to "و",
        "ai" to "ے",
        "au" to "و",
        "u" to "ا",
    )

    /**
     * Longest-first Roman -> Urdu table for unknown words. Built only from
     * Urdu-script entries, so Devanagari and Sindhi characters never leak
     * into Roman-to-Urdu output.
     */
    private val REVERSE_CHAR_MAP: List<Pair<String, String>> = buildList {
        val seen = mutableSetOf<String>()
        for ((roman, target) in REVERSE_URDU_OVERRIDES) {
            if (seen.add(roman)) add(roman to target)
        }
        for ((urdu, roman) in URDU_CHAR_MAP) {
            val key = roman.lowercase()
            if (key.isNotEmpty() && seen.add(key)) add(key to urdu.toString())
        }
    }.sortedByDescending { it.first.length }

    /** One Urdu word and its Roman Urdu transliteration for 1:1 timing parity. */
    data class RomanUrduToken(val urdu: String, val roman: String)

    /** Urdu/Arabic script words with their Roman Urdu transliteration, in order. */
    fun tokenizeWithMapping(text: String): List<RomanUrduToken> =
        findWordTokenMatches(text).map { token ->
            RomanUrduToken(urdu = token.value, roman = transliterateWord(token.value))
        }

    /** True when the text contains Urdu/Arabic script characters. */
    fun isUrduOrArabicScript(text: String): Boolean = CaptionRtl.containsRtlScript(text)

    /** Reverse transliteration: Roman Urdu back to Urdu script (best effort, dictionary + phonetic). */
    fun transliterateToUrdu(text: String): String {
        if (text.isBlank()) return text
        val lines = text.split('\n')
        return lines.joinToString("\n") { line ->
            val tokens = line.split(Regex("(?<=\\s)|(?=\\s)"))
            tokens.joinToString("") { token ->
                if (token.isBlank()) token else transliterateWordToUrdu(token)
            }
        }
    }

    private fun transliterateWordToUrdu(word: String): String {
        if (word.isBlank()) return word
        var prefix = ""
        var suffix = ""
        var core = word
        while (core.isNotEmpty() && !isLetterOrMark(core.first())) {
            prefix += core.first()
            core = core.substring(1)
        }
        while (core.isNotEmpty() && !isLetterOrMark(core.last())) {
            suffix = core.last() + suffix
            core = core.substring(0, core.length - 1)
        }
        if (core.isEmpty()) return word
        val direct = REVERSE_WORD_DICTIONARY[core.lowercase()]
        if (direct != null) return prefix + direct + suffix
        val lower = core.lowercase()
        return prefix + buildString {
            var i = 0
            while (i < lower.length) {
                val match = REVERSE_CHAR_MAP.firstOrNull { lower.startsWith(it.first, i) }
                if (match != null) {
                    append(match.second)
                    i += match.first.length
                } else {
                    append(lower[i])
                    i++
                }
            }
        } + suffix
    }

    /**
     * Converts a caption [TextOverlay] between Urdu Nastaliq and Roman Urdu,
     * updating text, font family, language tag, and active karaoke highlight offsets.
     */
    fun convertCaption(overlay: TextOverlay, toRomanUrdu: Boolean): TextOverlay {
        val currentText = overlay.text
        if (currentText.isBlank()) return overlay

        val isRtl = CaptionRtl.containsRtlScript(currentText)
        if (toRomanUrdu && !isRtl) return overlay // Already Latin/Roman
        if (!toRomanUrdu && isRtl) return overlay // Already Arabic/Urdu script

        val newText = if (toRomanUrdu) transliterate(currentText) else transliterateToUrdu(currentText)

        // Recalculate karaoke word highlight indices if present
        var newHighlightStart: Int? = null
        var newHighlightEnd: Int? = null

        val start = overlay.highlightStartUtf16
        val end = overlay.highlightEndUtf16
        if (start != null && end != null && start >= 0 && end > start && end <= currentText.length) {
            val origTokens = findWordTokenMatches(currentText)
            val romanTokens = findWordTokenMatches(newText)

            val highlightedTokenIdx = origTokens.indexOfFirst { token ->
                token.range.first <= start && token.range.last + 1 >= end
            }
            if (highlightedTokenIdx in romanTokens.indices) {
                val matchingToken = romanTokens[highlightedTokenIdx]
                newHighlightStart = matchingToken.range.first
                newHighlightEnd = matchingToken.range.last + 1
            }
        }

        val fingerprint = TextOverlayKaraoke.fingerprint(newText)
        return overlay.copy(
            text = newText,
            captionLanguage = if (toRomanUrdu) "ur-Latn" else "ur",
            fontFamily = if (toRomanUrdu) "sans" else "urdu_nastaliq",
            highlightStartUtf16 = newHighlightStart,
            highlightEndUtf16 = newHighlightEnd,
            highlightSourceFingerprint = if (newHighlightStart != null) fingerprint else overlay.highlightSourceFingerprint,
        )
    }

    /** Finds word tokens with Unicode letter and mark awareness. */
    fun findWordTokenMatches(text: String): List<MatchResult> =
        Regex("[\\p{L}\\p{M}\\p{N}]+(?:['’][\\p{L}\\p{M}\\p{N}]+)*").findAll(text).toList()
}
