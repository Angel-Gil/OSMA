package com.osma.app.domain.model

/**
 * Romanizador local offline para letras en coreano (Hangul), japones (Hiragana/Katakana) y cirilico.
 */
object LyricsTextProcessor {

    private val HANGUL_INITIALS = arrayOf(
        "g", "kk", "n", "d", "tt", "r", "m", "b", "pp",
        "s", "ss", "", "j", "jj", "ch", "k", "t", "p", "h"
    )
    private val HANGUL_MEDIALS = arrayOf(
        "a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa", "wae",
        "oe", "yo", "u", "wo", "we", "wi", "yu", "eu", "ui", "i"
    )
    private val HANGUL_FINALS = arrayOf(
        "", "k", "k", "k", "n", "n", "n", "t", "l", "k", "m", "l", "l", "l", "p",
        "l", "m", "p", "p", "t", "t", "ng", "t", "t", "k", "t", "p", "t"
    )

    private val CYRILLIC_MAP: Map<Char, String> = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d",
        'е' to "e", 'ё' to "yo", 'ж' to "zh", 'з' to "z", 'и' to "i",
        'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n",
        'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t",
        'у' to "u", 'ф' to "f", 'х' to "kh", 'ц' to "ts", 'ч' to "ch",
        'ш' to "sh", 'щ' to "shch", 'ъ' to "", 'ы' to "y", 'ь' to "",
        'э' to "e", 'ю' to "yu", 'я' to "ya", 'є' to "ye", 'і' to "i",
        'ї' to "yi", 'ґ' to "g"
    )

    private val KANA_DIGRAPHS: Map<String, String> = mapOf(
        "きゃ" to "kya", "きゅ" to "kyu", "きょ" to "kyo",
        "しゃ" to "sha", "しゅ" to "shu", "しょ" to "sho",
        "ちゃ" to "cha", "ちゅ" to "chu", "ちょ" to "cho",
        "にゃ" to "nya", "にゅ" to "nyu", "にょ" to "nyo",
        "ひゃ" to "hya", "ひゅ" to "hyu", "ひょ" to "hyo",
        "みゃ" to "mya", "みゅ" to "myu", "みょ" to "myo",
        "りゃ" to "rya", "りゅ" to "ryu", "りょ" to "ryo",
        "ぎゃ" to "gya", "ぎゅ" to "gyu", "ぎょ" to "gyo",
        "じゃ" to "ja", "じゅ" to "ju", "じょ" to "jo",
        "びゃ" to "bya", "びゅ" to "byu", "びょ" to "byo",
        "ぴゃ" to "pya", "ぴゅ" to "pyu", "ぴょ" to "pyo",
        "ふぁ" to "fa", "ふぃ" to "fi", "ふぇ" to "fe", "ふぉ" to "fo",
        "てぃ" to "ti", "でぃ" to "di", "ゔぁ" to "va", "ゔぃ" to "vi", "ゔぇ" to "ve", "ゔぉ" to "vo"
    )

    private val KANA_SINGLE: Map<Char, String> = mapOf(
        'あ' to "a", 'い' to "i", 'う' to "u", 'え' to "e", 'お' to "o",
        'か' to "ka", 'き' to "ki", 'く' to "ku", 'け' to "ke", 'こ' to "ko",
        'さ' to "sa", 'し' to "shi", 'す' to "su", 'せ' to "se", 'そ' to "so",
        'た' to "ta", 'ち' to "chi", 'つ' to "tsu", 'て' to "te", 'と' to "to",
        'な' to "na", 'に' to "ni", 'ぬ' to "nu", 'ね' to "ne", 'の' to "no",
        'は' to "ha", 'ひ' to "hi", 'ふ' to "fu", 'へ' to "he", 'ほ' to "ho",
        'ま' to "ma", 'み' to "mi", 'む' to "mu", 'め' to "me", 'も' to "mo",
        'や' to "ya", 'ゆ' to "yu", 'よ' to "yo",
        'ら' to "ra", 'り' to "ri", 'る' to "ru", 'れ' to "re", 'ろ' to "ro",
        'わ' to "wa", 'ゐ' to "wi", 'ゑ' to "we", 'を' to "o", 'ん' to "n",
        'が' to "ga", 'ぎ' to "gi", 'ぐ' to "gu", 'げ' to "ge", 'ご' to "go",
        'ざ' to "za", 'じ' to "ji", 'ず' to "zu", 'ぜ' to "ze", 'ぞ' to "zo",
        'だ' to "da", 'ぢ' to "ji", 'づ' to "zu", 'で' to "de", 'ど' to "do",
        'ば' to "ba", 'び' to "bi", 'ぶ' to "bu", 'べ' to "be", 'ぼ' to "bo",
        'ぱ' to "pa", 'ぴ' to "pi", 'ぷ' to "pu", 'ぺ' to "pe", 'ぽ' to "po",
        'ぁ' to "a", 'ぃ' to "i", 'ぅ' to "u", 'ぇ' to "e", 'ぉ' to "o",
        'ゃ' to "ya", 'ゅ' to "yu", 'ょ' to "yo", 'ゔ' to "vu"
    )

    fun needsRomanization(text: String): Boolean = text.any { ch ->
        isHangul(ch) || isKana(ch) || isCyrillic(ch)
    }

    fun romanize(text: String): String? {
        if (!needsRomanization(text)) return null
        val normalized = StringBuilder(text.length)
        for (ch in text) {
            normalized.append(if (ch in '\u30A1'..'\u30F6') (ch.code - 0x60).toChar() else ch)
        }
        val source = normalized.toString()
        val result = StringBuilder(source.length * 2)
        var i = 0
        var geminateNext = false

        while (i < source.length) {
            val ch = source[i]
            when {
                isHangul(ch) -> {
                    val syllableIndex = ch.code - 0xAC00
                    val initial = syllableIndex / (21 * 28)
                    val medial = (syllableIndex % (21 * 28)) / 28
                    val final = syllableIndex % 28
                    result.append(HANGUL_INITIALS[initial])
                    result.append(HANGUL_MEDIALS[medial])
                    result.append(HANGUL_FINALS[final])
                    i += 1
                }
                ch == 'っ' -> {
                    geminateNext = true
                    i += 1
                }
                ch == 'ー' -> {
                    val lastVowel = result.lastOrNull { it in "aeiou" }
                    if (lastVowel != null) result.append(lastVowel)
                    i += 1
                }
                isHiragana(ch) -> {
                    val pair = if (i + 1 < source.length) source.substring(i, i + 2) else null
                    val mappedPair = pair?.let { KANA_DIGRAPHS[it] }
                    val token = mappedPair ?: KANA_SINGLE[ch]
                    if (token != null) {
                        if (geminateNext && token.isNotEmpty() && token[0] !in "aeiou") {
                            result.append(token[0])
                        }
                        geminateNext = false
                        result.append(token)
                        i += if (mappedPair != null) 2 else 1
                    } else {
                        geminateNext = false
                        result.append(ch)
                        i += 1
                    }
                }
                isCyrillic(ch) -> {
                    geminateNext = false
                    val mapped = CYRILLIC_MAP[ch.lowercaseChar()]
                    if (mapped != null) {
                        if (ch.isUpperCase() && mapped.isNotEmpty()) {
                            result.append(mapped.replaceFirstChar { it.uppercaseChar() })
                        } else {
                            result.append(mapped)
                        }
                    } else {
                        result.append(ch)
                    }
                    i += 1
                }
                else -> {
                    geminateNext = false
                    result.append(ch)
                    i += 1
                }
            }
        }
        return result.toString().trim().takeIf { it.isNotEmpty() }
    }

    private fun isHangul(ch: Char): Boolean = ch in '\uAC00'..'\uD7A3'
    private fun isHiragana(ch: Char): Boolean = ch in '\u3041'..'\u309F'
    private fun isKana(ch: Char): Boolean = ch in '\u3041'..'\u30FA' || ch == 'ー'
    private fun isCyrillic(ch: Char): Boolean = ch in '\u0400'..'\u04FF'
}
