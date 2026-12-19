package com.example.ai

/**
 * Intelligent Devanagari (Hindi) to English / Latin transliteration and entity normalization engine.
 *
 * Specifically designed for Indian names, transport operators, and alphanumeric entities in DNHA ACADEMY.
 *
 * Examples:
 * अभिषेक -> Abhishek
 * विमल   -> Vimal
 * राहुल  -> Rahul
 * अमित   -> Amit
 * संदीप  -> Sandeep (and Sandip)
 * सुनील  -> Sunil (and Suneel)
 * राजेश  -> Rajesh
 * सी हॉक -> Sea Hawk
 */
object DevanagariTransliterator {

    // Devanagari digits to ASCII digits
    private val DEVANAGARI_DIGITS_MAP = mapOf(
        '०' to '0', '१' to '1', '२' to '2', '३' to '3', '४' to '4',
        '५' to '5', '६' to '6', '७' to '7', '८' to '8', '९' to '9'
    )

    // Independent Vowels
    private val INDEPENDENT_VOWELS = mapOf(
        'अ' to "a",
        'आ' to "aa",
        'इ' to "i",
        'ई' to "ee",
        'उ' to "u",
        'ऊ' to "oo",
        'ऋ' to "ri",
        'ए' to "e",
        'ऐ' to "ai",
        'ओ' to "o",
        'औ' to "au",
        'ऑ' to "o"
    )

    // Dependent Vowel Signs (Matras)
    private val MATRAS = mapOf(
        'ा' to "a",
        'ि' to "i",
        'ी' to "ee",
        'ु' to "u",
        'ू' to "oo",
        'ृ' to "ri",
        'े' to "e",
        'ै' to "ai",
        'ो' to "o",
        'ौ' to "au",
        'ॉ' to "aw"
    )

    // Consonant base sounds (without vowel)
    private val CONSONANTS = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "ng",
        'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "ny",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
        'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
        'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v",
        'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h"
    )

    private val NUKTA_CONSONANTS = mapOf(
        'क' to "q", 'ख' to "kh", 'ग' to "gh", 'ज' to "z",
        'ड' to "r", 'ढ' to "rh", 'फ' to "f", 'य' to "y"
    )

    private const val VIRAMA = '्'
    private const val NUKTA = '़'
    private const val ANUSVARA = 'ं'
    private const val CHANDRABINDU = 'ँ'
    private const val VISARGA = 'ः'

    /**
     * Checks if the text contains Devanagari characters.
     */
    fun containsDevanagari(text: String): Boolean {
        for (char in text) {
            val code = char.code
            if (code in 0x0900..0x097F) return true
        }
        return false
    }

    /**
     * Normalizes Devanagari digits (०-९) to ASCII digits (0-9).
     */
    fun normalizeDevanagariDigits(text: String): String {
        val sb = StringBuilder(text.length)
        for (char in text) {
            sb.append(DEVANAGARI_DIGITS_MAP[char] ?: char)
        }
        return sb.toString()
    }

    /**
     * Transliterates a Devanagari word or phrase into phonetic English Latin script.
     */
    fun transliterate(input: String): String {
        val clean = normalizeDevanagariDigits(input.trim())
        if (!containsDevanagari(clean)) {
            return clean
        }

        // Handle known compound phrases (such as Transport names)
        val normalizedPhrase = checkSpecialPhrases(clean)
        if (normalizedPhrase != null) {
            return normalizedPhrase
        }

        val words = clean.split(Regex("""\s+"""))
        return words.joinToString(" ") { word ->
            transliterateWord(word)
        }
    }

    /**
     * Transliterates a single Hindi Devanagari word into English with proper schwa deletion rules.
     */
    private fun transliterateWord(word: String): String {
        if (!containsDevanagari(word)) return word

        val sb = StringBuilder()
        val len = word.length
        var i = 0

        while (i < len) {
            val char = word[i]

            // Check independent vowels
            val indVowel = INDEPENDENT_VOWELS[char]
            if (indVowel != null) {
                sb.append(indVowel)
                i++
                continue
            }

            // Check consonants
            val isConsonant = CONSONANTS.containsKey(char)
            if (isConsonant) {
                var consonantSound = CONSONANTS[char] ?: "$char"

                // Check if followed by Nukta
                var nextIdx = i + 1
                if (nextIdx < len && word[nextIdx] == NUKTA) {
                    consonantSound = NUKTA_CONSONANTS[char] ?: consonantSound
                    nextIdx++
                }

                sb.append(consonantSound)

                // Check what follows the consonant
                if (nextIdx < len) {
                    val nextChar = word[nextIdx]
                    if (nextChar == VIRAMA) {
                        // Halant: suppresses inherent 'a', binds to next consonant
                        i = nextIdx + 1
                        continue
                    } else if (MATRAS.containsKey(nextChar)) {
                        val matraSound = MATRAS[nextChar] ?: ""
                        sb.append(matraSound)
                        i = nextIdx + 1
                        // Check if followed by Anusvara (e.g. ों -> on)
                        if (i < len && (word[i] == ANUSVARA || word[i] == CHANDRABINDU)) {
                            sb.append("n")
                            i++
                        }
                        continue
                    } else if (nextChar == ANUSVARA || nextChar == CHANDRABINDU) {
                        sb.append("an")
                        i = nextIdx + 1
                        continue
                    } else if (nextChar == VISARGA) {
                        sb.append("ah")
                        i = nextIdx + 1
                        continue
                    } else if (CONSONANTS.containsKey(nextChar) || INDEPENDENT_VOWELS.containsKey(nextChar)) {
                        // Inherent 'a' before another consonant/vowel
                        sb.append("a")
                        i = nextIdx
                        continue
                    } else {
                        // Non-Devanagari or punctuation
                        i = nextIdx
                        continue
                    }
                } else {
                    // Word-final consonant: Hindi schwa-deletion (no trailing 'a')
                    i = nextIdx
                    continue
                }
            } else if (MATRAS.containsKey(char)) {
                // Isolated matra
                sb.append(MATRAS[char])
                i++
            } else if (char == ANUSVARA || char == CHANDRABINDU) {
                sb.append("n")
                i++
            } else {
                // Keep Latin letters, numbers, punctuation
                sb.append(char)
                i++
            }
        }

        val result = sb.toString()
        return capitalize(result)
    }

    /**
     * Generates common English spelling variants for an Indian name.
     * E.g. "Sunil" <-> "Suneel", "Sandeep" <-> "Sandip", "Vimal" <-> "Wimal".
     */
    fun generateSearchVariants(name: String): List<String> {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return emptyList()

        val variants = mutableSetOf<String>()
        variants.add(capitalize(trimmed))
        variants.add(trimmed.lowercase())

        val lower = trimmed.lowercase()

        // 1. ee <-> i (e.g. Sandeep <-> Sandip, Suneel <-> Sunil, Deepak <-> Dipak)
        if (lower.contains("ee")) {
            val withI = lower.replace("ee", "i")
            variants.add(capitalize(withI))
        }
        if (lower.contains("i")) {
            val withEe = lower.replace("i", "ee")
            variants.add(capitalize(withEe))
        }

        // 2. oo <-> u (e.g. Anoop <-> Anup, Pooja <-> Puja)
        if (lower.contains("oo")) {
            val withU = lower.replace("oo", "u")
            variants.add(capitalize(withU))
        }
        if (lower.contains("u")) {
            val withOo = lower.replace("u", "oo")
            variants.add(capitalize(withOo))
        }

        // 3. v <-> w (e.g. Vikas <-> Wikas, Pavan <-> Pawan)
        if (lower.contains("v")) {
            val withW = lower.replace("v", "w")
            variants.add(capitalize(withW))
        }
        if (lower.contains("w")) {
            val withV = lower.replace("w", "v")
            variants.add(capitalize(withV))
        }

        // 4. Special cases:
        // "suneel" -> "Sunil"
        if (lower == "suneel") variants.add("Sunil")
        if (lower == "sunil") variants.add("Suneel")

        // "seahawk" / "see hok" -> "Sea Hawk"
        if (lower.contains("see") && lower.contains("hok") || lower.contains("sea") && lower.contains("hawk")) {
            variants.add("Sea Hawk")
        }

        return variants.toList()
    }

    private fun checkSpecialPhrases(text: String): String? {
        val normalized = text.lowercase().trim()
        // Transport operators in DNHA ACADEMY
        if (normalized.contains("सी हॉक") || normalized.contains("सीहॉक") || normalized.contains("सी हाक") || normalized.contains("सीहाक")) {
            return "Sea Hawk"
        }
        if (normalized.contains("राजीव ट्रेवल्स") || normalized.contains("राजीव ट्रैवल्स") || normalized.contains("राजीव ट्रैवल") || normalized.contains("राजीव")) {
            return "Rajeev Travels"
        }
        if (normalized.contains("एक्सपैट्रिया") || normalized.contains("एक्स्पैट्रिया") || normalized.contains("एक्सपेक्ट्रिया") || normalized.contains("एक्सपटारिया")) {
            return "Expatria"
        }

        // Common stoppages in DNHA ACADEMY
        if (normalized.contains("मानेसर")) {
            return "Manesar"
        }
        if (normalized.contains("बिलासपुर")) {
            return "Bilaspur"
        }
        if (normalized.contains("धारूहेड़ा") || normalized.contains("धारूहेडा")) {
            return "Dharuhera"
        }
        if (normalized.contains("पटौदी")) {
            return "Pataudi"
        }
        if (normalized.contains("रेवाड़ी") || normalized.contains("रेवाडी")) {
            return "Rewari"
        }
        if (normalized.contains("कापसहेड़ा") || normalized.contains("कापसहेडा")) {
            return "Kapashera"
        }
        if (normalized.contains("महिपालपुर")) {
            return "Mahipalpur"
        }
        if (normalized.contains("धौला कुआँ") || normalized.contains("धौला कुआ") || normalized.contains("धौला कुआं")) {
            return "Dhaula Kuan"
        }
        if (normalized.contains("झाड़सा") || normalized.contains("झाड़सा") || normalized.contains("झारसा")) {
            return "Jharsa"
        }
        if (normalized.contains("घिटोरनी") || normalized.contains("घिटोरनी")) {
            return "Ghitorni"
        }
        if (normalized.contains("आया नगर") || normalized.contains("आयानगर")) {
            return "Aaya Nagar"
        }
        if (normalized.contains("नेहरू प्लेस") || normalized.contains("नेहरु प्लेस")) {
            return "Nehru Place"
        }
        if (normalized.contains("हौज खास")) {
            return "Hauz Khas"
        }
        if (normalized.contains("मेहरौली")) {
            return "Mehrauli"
        }
        if (normalized.contains("छतरपुर")) {
            return "Chhatarpur"
        }
        if (normalized.contains("सिकंदरपुर")) {
            return "Sikanderpur"
        }
        if (normalized.contains("इफको चौक") || normalized.contains("इफ्को चौक")) {
            return "IFFCO Chowk"
        }
        if (normalized.contains("राजीव चौक")) {
            return "Rajeev Chowk"
        }
        if (normalized.contains("हीरो होंडा चौक") || normalized.contains("हीरो होंडा")) {
            return "Hero Honda Chowk"
        }
        if (normalized.contains("खेड़की दौला") || normalized.contains("खेड़की दौला") || normalized.contains("खेड़की")) {
            return "Kherki Daula"
        }
        return null
    }

    /**
     * Normalizes Hindi stoppage names and phrases to match stored database stoppage names.
     * E.g. "सेक्टर 9 पेट्रोल पंप" -> "Sector 9 Petrol Pump"
     * "मानेसर" -> "Manesar"
     */
    fun normalizeStoppageName(input: String): String {
        var clean = normalizeDevanagariDigits(input.trim())
        if (clean.isBlank()) return ""

        // Check exact known phrases first
        val special = checkSpecialPhrases(clean)
        if (special != null) return special

        // Replace common Hindi stoppage keywords with English equivalents
        val replacements = listOf(
            Regex("""(?:सेक्टर|सैक्टर)\s*(\d+)""", RegexOption.IGNORE_CASE) to "Sector $1",
            Regex("""(?:सेक्टर|सैक्टर)""", RegexOption.IGNORE_CASE) to "Sector",
            Regex("""(?:पेट्रोल\s*पंप|पैट्रोल\s*पंप|पेट्रोलपंप)""", RegexOption.IGNORE_CASE) to "Petrol Pump",
            Regex("""(?:बस\s*स्टैंड|बस\s*अड्डा|बस\s*स्टॉप)""", RegexOption.IGNORE_CASE) to "Bus Stand",
            Regex("""(?:मेट्रो\s*स्टेशन|मेट्रो)""", RegexOption.IGNORE_CASE) to "Metro Station",
            Regex("""(?:रेलवे\s*स्टेशन)""", RegexOption.IGNORE_CASE) to "Railway Station",
            Regex("""(?:फ्लाईओवर|फ्लाइओवर)""", RegexOption.IGNORE_CASE) to "Flyover",
            Regex("""(?:चौक)""", RegexOption.IGNORE_CASE) to "Chowk",
            Regex("""(?:मोड़|मोड)""", RegexOption.IGNORE_CASE) to "More",
            Regex("""(?:रेड\s*लाइट)""", RegexOption.IGNORE_CASE) to "Red Light",
            Regex("""(?:स्कूल)""", RegexOption.IGNORE_CASE) to "School",
            Regex("""(?:अस्पताल|हॉस्पिटल)""", RegexOption.IGNORE_CASE) to "Hospital",
            Regex("""(?:विहार)""", RegexOption.IGNORE_CASE) to "Vihar",
            Regex("""(?:नगर)""", RegexOption.IGNORE_CASE) to "Nagar",
            Regex("""(?:गांव|गाँव)""", RegexOption.IGNORE_CASE) to "Village",
            Regex("""(?:मंडी|मण्डी)""", RegexOption.IGNORE_CASE) to "Mandi",
            Regex("""(?:पुल)""", RegexOption.IGNORE_CASE) to "Bridge"
        )

        for ((regex, replacement) in replacements) {
            clean = regex.replace(clean, replacement)
        }

        // If any Devanagari words still remain, transliterate them
        val tokens = clean.split(Regex("""\s+"""))
        return tokens.joinToString(" ") { token ->
            if (containsDevanagari(token)) {
                transliterateWord(token)
            } else {
                token
            }
        }.trim()
    }

    fun capitalize(s: String): String {
        if (s.isEmpty()) return s
        val words = s.split(" ")
        return words.joinToString(" ") { w ->
            if (w.isEmpty()) "" else w.substring(0, 1).uppercase() + w.substring(1).lowercase()
        }
    }
}
