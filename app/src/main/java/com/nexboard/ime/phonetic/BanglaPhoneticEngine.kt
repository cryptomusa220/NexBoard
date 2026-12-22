package com.nexboard.ime.phonetic

/**
 * Fast, offline Avro / Gboard-style English-to-Bangla phonetic transliterator.
 * Example: "ami bangla likhi" -> "আমি বাংলা লিখি"
 */
object BanglaPhoneticEngine {

    private val commonWords = mapOf(
        "ami" to listOf("আমি", "আমী"),
        "tumi" to listOf("তুমি"),
        "apni" to listOf("আপনি"),
        "she" to listOf("সে", "শে"),
        "se" to listOf("সে"),
        "amra" to listOf("আমরা"),
        "tomra" to listOf("তোমরা"),
        "tara" to listOf("তারা"),
        "bangla" to listOf("বাংলা"),
        "bangladesh" to listOf("বাংলাদেশ"),
        "kemon" to listOf("কেমন"),
        "acho" to listOf("আছো", "আছ"),
        "aso" to listOf("আছো", "আসো"),
        "achi" to listOf("আছি"),
        "valo" to listOf("ভালো", "ভাল"),
        "bhalo" to listOf("ভালো", "ভাল"),
        "kotha" to listOf("কথা"),
        "kothay" to listOf("কোথায়", "কোথায়"),
        "ki" to listOf("কি", "কী"),
        "keno" to listOf("কেন", "কেনো"),
        "kobe" to listOf("কবে"),
        "kivabe" to listOf("কীভাবে", "কিভাবে"),
        "kibhabe" to listOf("কীভাবে", "কিভাবে"),
        "ekhon" to listOf("এখন"),
        "akhon" to listOf("এখন"),
        "aj" to listOf("আজ"),
        "ajke" to listOf("আজকে"),
        "kal" to listOf("কাল"),
        "kalke" to listOf("কালকে"),
        "hobe" to listOf("হবে"),
        "hoy" to listOf("হয়", "হয়"),
        "hoye" to listOf("হয়ে", "হয়ে"),
        "hoyeche" to listOf("হয়েছে", "হয়েছে"),
        "korbo" to listOf("করব", "করবো"),
        "korchi" to listOf("করছি"),
        "koro" to listOf("করো", "কর"),
        "kore" to listOf("করে"),
        "korte" to listOf("করতে"),
        "chai" to listOf("চাই"),
        "chao" to listOf("চাও"),
        "jabo" to listOf("যাব", "যাবো"),
        "jao" to listOf("যাও"),
        "jai" to listOf("যাই"),
        "thik" to listOf("ঠিক"),
        "ache" to listOf("আছে"),
        "ase" to listOf("আছে", "আসে"),
        "na" to listOf("না"),
        "nai" to listOf("নাই"),
        "nei" to listOf("নেই"),
        "ha" to listOf("হ্যাঁ", "হা"),
        "hya" to listOf("হ্যাঁ"),
        "ji" to listOf("জি", "জ্বি"),
        "bhai" to listOf("ভাই"),
        "vai" to listOf("ভাই"),
        "apu" to listOf("আপু"),
        "bondhu" to listOf("বন্ধু"),
        "dhonnobad" to listOf("ধন্যবাদ"),
        "shundor" to listOf("সুন্দর"),
        "sundor" to listOf("সুন্দর"),
        "shob" to listOf("সব"),
        "sob" to listOf("সব"),
        "kisu" to listOf("কিছু"),
        "kichu" to listOf("কিছু"),
        "amar" to listOf("আমার"),
        "tomar" to listOf("তোমার"),
        "apnar" to listOf("আপনার"),
        "tar" to listOf("তার"),
        "amader" to listOf("আমাদের"),
        "onek" to listOf("অনেক"),
        "khub" to listOf("খুব"),
        "ektu" to listOf("একটু"),
        "ekdom" to listOf("একদম"),
        "kintu" to listOf("কিন্তু"),
        "ar" to listOf("আর"),
        "aar" to listOf("আর"),
        "ebong" to listOf("এবং"),
        "ba" to listOf("বা"),
        "tobe" to listOf("তবে"),
        "jodi" to listOf("যদি"),
        "tahole" to listOf("তাহলে"),
        "to" to listOf("তো"),
        "eta" to listOf("এটা"),
        "ota" to listOf("ওটা"),
        "seta" to listOf("সেটা"),
        "ei" to listOf("এই"),
        "oi" to listOf("ওই"),
        "sei" to listOf("সেই"),
        "likhi" to listOf("লিখি"),
        "lekha" to listOf("লেখা"),
        "bolbo" to listOf("বলব", "বলবো"),
        "bolo" to listOf("বলো", "বল"),
        "bolchi" to listOf("বলছি"),
        "shomoy" to listOf("সময়", "সময়"),
        "somoy" to listOf("সময়", "সময়"),
        "kaj" to listOf("কাজ"),
        "phone" to listOf("ফোন"),
        "keyboard" to listOf("কিবোর্ড")
    )

    private val fullVowels = listOf(
        "o" to "অ",
        "a" to "আ",
        "aa" to "আ",
        "i" to "ই",
        "ee" to "ঈ",
        "I" to "ঈ",
        "u" to "উ",
        "oo" to "ঊ",
        "U" to "ঊ",
        "rri" to "ঋ",
        "e" to "এ",
        "OI" to "ঐ",
        "oi" to "ঐ",
        "O" to "ও",
        "OU" to "ঔ",
        "ou" to "ঔ"
    ).sortedByDescending { it.first.length }

    private val vowelKars = listOf(
        "o" to "",
        "a" to "া",
        "aa" to "া",
        "i" to "ি",
        "ee" to "ী",
        "I" to "ী",
        "u" to "ু",
        "oo" to "ূ",
        "U" to "ূ",
        "rri" to "ৃ",
        "e" to "ে",
        "OI" to "ৈ",
        "oi" to "ৈ",
        "O" to "ো",
        "OU" to "ৌ",
        "ou" to "ৌ"
    ).sortedByDescending { it.first.length }

    private val consonants = listOf(
        "k" to "ক", "kh" to "খ", "g" to "গ", "gh" to "ঘ", "Ng" to "ঙ",
        "c" to "চ", "ch" to "ছ", "j" to "জ", "jh" to "ঝ", "NG" to "ঞ",
        "T" to "ট", "Th" to "ঠ", "D" to "ড", "Dh" to "ঢ", "N" to "ণ",
        "t" to "ত", "th" to "থ", "d" to "দ", "dh" to "ধ", "n" to "ন",
        "p" to "প", "ph" to "ফ", "f" to "ফ", "b" to "ব", "bh" to "ভ", "v" to "ভ", "m" to "ম",
        "z" to "য", "r" to "র", "l" to "ল",
        "sh" to "শ", "S" to "শ", "Sh" to "ষ", "s" to "স", "h" to "হ",
        "R" to "ড়", "Rh" to "ঢ়", "y" to "য়", "Y" to "য়",
        "t``" to "ৎ", "ng" to "ং", ":" to "ঃ", "^" to "ঁ",
        "ksh" to "ক্ষ", "kkh" to "ক্ষ", "x" to "ক্স",
        "w" to "ও", "q" to "ক"
    ).sortedByDescending { it.first.length }

    private val digits = mapOf(
        '0' to '০', '1' to '১', '2' to '২', '3' to '৩', '4' to '৪',
        '5' to '৫', '6' to '৬', '7' to '৭', '8' to '৮', '9' to '৯'
    )

    fun candidates(input: String): List<String> {
        if (input.isBlank()) return emptyList()
        val lower = input.lowercase()
        val result = LinkedHashSet<String>()

        // 1. Exact common-word dictionary hit
        commonWords[lower]?.let { result.addAll(it) }

        // 2. Algorithmic phonetic conversion
        val primary = transliterate(input)
        if (primary.isNotEmpty()) result.add(primary)

        // 3. Variant with 'o' as ও-কার at end if word ends in 'o'
        if (lower.endsWith("o") && lower.length > 2) {
            val alt = transliterate(input.dropLast(1) + "O")
            if (alt.isNotEmpty()) result.add(alt)
        }

        // 4. Prefix matches from common words
        if (lower.length >= 2) {
            commonWords.entries
                .asSequence()
                .filter { it.key.startsWith(lower) && it.key != lower }
                .take(3)
                .forEach { entry -> result.addAll(entry.value) }
        }

        // 5. Raw English fallback (like Gboard keeps English word as last option)
        result.add(input)
        return result.toList().take(6)
    }

    fun transliterate(raw: String): String {
        if (raw.isEmpty()) return ""
        val sb = StringBuilder()
        var i = 0
        var prevWasConsonant = false

        while (i < raw.length) {
            val ch = raw[i]

            // Digits
            val digit = digits[ch]
            if (digit != null) {
                sb.append(digit)
                prevWasConsonant = false
                i++
                continue
            }

            // Punctuation
            if (ch == '.') {
                sb.append("।")
                prevWasConsonant = false
                i++
                continue
            }

            // Try matching consonant
            val consMatch = consonants.firstOrNull { raw.startsWith(it.first, i) }
            if (consMatch != null) {
                val nextIdx = i + consMatch.first.length
                // Join consecutive consonants with hosonto (্) when appropriate
                if (prevWasConsonant && consMatch.first != "ng" && consMatch.first != "^" && consMatch.first != ":") {
                    // Add juktakkhor hosonto for natural clusters (e.g., bangla -> ং/ঙ্গ, kintu -> ন্তু, shundor -> ন্দ)
                    val lastChar = sb.lastOrNull()
                    if (lastChar != null && lastChar !in listOf('ং', 'ঃ', 'ঁ', 'ৎ', ' ')) {
                        sb.append('্')
                    }
                }
                sb.append(consMatch.second)
                prevWasConsonant = consMatch.first !in listOf("ng", "^", ":", "t``")
                i = nextIdx
                continue
            }

            // Try matching vowel
            val vowelList = if (prevWasConsonant) vowelKars else fullVowels
            val vowelMatch = vowelList.firstOrNull { raw.startsWith(it.first, i) }
            if (vowelMatch != null) {
                sb.append(vowelMatch.second)
                prevWasConsonant = false
                i += vowelMatch.first.length
                continue
            }

            // Fallback: keep character as-is
            sb.append(ch)
            prevWasConsonant = false
            i++
        }

        return sb.toString()
    }
}
