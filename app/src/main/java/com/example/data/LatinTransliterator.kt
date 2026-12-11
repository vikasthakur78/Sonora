package com.example.data

import android.icu.text.Transliterator
import android.os.Build

/**
 * Pure on-device script-to-Latin transliteration engine.
 * - Korean Hangul syllables are decomposed and romanized locally using Revised Romanization rules.
 * - Japanese Hiragana & Katakana are converted directly via Hepburn tables (supporting digraphs, sokuon, and chōonpu).
 * - Other non-Latin scripts (Cyrillic, Greek, Arabic, Devnagari, Hanzi, etc.) use Android ICU Transliterator on API 29+.
 * Nothing is sent off-device. Returns null when the input is already in Latin letters.
 */
object LatinTransliterator {

    private val ONSETS = arrayOf(
        "g", "kk", "n", "d", "tt", "r", "m", "b", "pp",
        "s", "ss", "", "j", "jj", "ch", "k", "t", "p", "h"
    )

    private val VOWELS = arrayOf(
        "a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o",
        "wa", "wae", "oe", "yo", "u", "wo", "we", "wi", "yu",
        "eu", "ui", "i"
    )

    private val CODAS = arrayOf(
        "", "k", "k", "k", "n", "n", "n", "t", "l", "l", "l",
        "l", "l", "l", "l", "l", "m", "p", "p", "t", "t",
        "ng", "t", "t", "k", "t", "p", "t"
    )

    private val HIRAGANA_DIGRAPHS = mapOf(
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
        "ぴゃ" to "pya", "ぴゅ" to "pyu", "ぴょ" to "pyo"
    )

    private val KANA_SINGLE = mapOf(
        'あ' to "a", 'い' to "i", 'う' to "u", 'え' to "e", 'お' to "o",
        'か' to "ka", 'き' to "ki", 'く' to "ku", 'け' to "ke", 'こ' to "ko",
        'さ' to "sa", 'し' to "shi", 'す' to "su", 'せ' to "se", 'そ' to "so",
        'た' to "ta", 'ち' to "chi", 'つ' to "tsu", 'て' to "te", 'と' to "to",
        'な' to "na", 'に' to "ni", 'ぬ' to "nu", 'ね' to "ne", 'の' to "no",
        'は' to "ha", 'ひ' to "hi", 'ふ' to "fu", 'へ' to "he", 'ほ' to "ho",
        'ま' to "ma", 'み' to "mi", 'む' to "mu", 'め' to "me", 'も' to "mo",
        'や' to "ya", 'ゆ' to "yu", 'よ' to "yo",
        'ら' to "ra", 'り' to "ri", 'る' to "ru", 'れ' to "re", 'ろ' to "ro",
        'わ' to "wa", 'を' to "wo", 'ん' to "n",
        'が' to "ga", 'ぎ' to "gi", 'ぐ' to "gu", 'げ' to "ge", 'ご' to "go",
        'ざ' to "za", 'じ' to "ji", 'ず' to "zu", 'ぜ' to "ze", 'ぞ' to "zo",
        'だ' to "da", 'ぢ' to "ji", 'づ' to "zu", 'で' to "de", 'ど' to "do",
        'ば' to "ba", 'び' to "bi", 'ぶ' to "bu", 'べ' to "be", 'ぼ' to "bo",
        'ぱ' to "pa", 'ぴ' to "pi", 'ぷ' to "pu", 'ぺ' to "pe", 'ぽ' to "po",
        'ぁ' to "a", 'ぃ' to "i", 'ぅ' to "u", 'ぇ' to "e", 'ぉ' to "o",
        'ゃ' to "ya", 'ゅ' to "yu", 'ょ' to "yo",
        'ゔ' to "vu"
    )

    private val icuTransliterator: Transliterator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { Transliterator.getInstance("Any-Latin; Latin-ASCII") }.getOrNull()
        } else {
            null
        }
    }

    fun containsNonLatinScript(text: String): Boolean {
        return text.any { ch ->
            val code = ch.code
            code > 0x024F && !Character.isWhitespace(ch) && !isCommonPunctuation(ch)
        }
    }

    fun toLatinIfNeeded(text: String): String? {
        if (text.isBlank() || !containsNonLatinScript(text)) return null
        val sb = StringBuilder(text.length * 2)
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            val code = ch.code

            // Korean Hangul Syllables (AC00..D7A3)
            if (code in 0xAC00..0xD7A3) {
                val syl = code - 0xAC00
                val onsetIdx = syl / (21 * 28)
                val vowelIdx = (syl % (21 * 28)) / 28
                val codaIdx = syl % 28
                sb.append(ONSETS[onsetIdx]).append(VOWELS[vowelIdx]).append(CODAS[codaIdx])
                i++
                continue
            }

            // Normalize Katakana (30A1..30F6) -> Hiragana (3041..3096) for unified Kana lookup
            val hiraChar = if (code in 0x30A1..0x30F6) (code - 0x60).toChar() else ch
            val nextHiraChar = if (i + 1 < text.length) {
                val nc = text[i + 1].code
                if (nc in 0x30A1..0x30F6) (nc - 0x60).toChar() else text[i + 1]
            } else '\u0000'

            // Chōonpu 'ー' lengthens the previous vowel
            if (ch == 'ー') {
                val prev = sb.lastOrNull()
                if (prev != null && prev in "aeiou") {
                    sb.append(prev)
                }
                i++
                continue
            }

            // Sokuon (small tsu 'っ'/'ッ') doubles the next consonant
            if (hiraChar == 'っ' && nextHiraChar != '\u0000') {
                val nextPair = if (i + 2 < text.length) {
                    val n2 = text[i + 2].code
                    val h2 = if (n2 in 0x30A1..0x30F6) (n2 - 0x60).toChar() else text[i + 2]
                    HIRAGANA_DIGRAPHS["$nextHiraChar$h2"]
                } else null
                val nextSingle = nextPair ?: KANA_SINGLE[nextHiraChar]
                val lead = nextSingle?.firstOrNull()
                if (lead != null && lead !in "aeiou") {
                    sb.append(if (lead == 'c') 't' else lead)
                }
                i++
                continue
            }

            // Kana digraph
            if (nextHiraChar != '\u0000') {
                val digraph = HIRAGANA_DIGRAPHS["$hiraChar$nextHiraChar"]
                if (digraph != null) {
                    sb.append(digraph)
                    i += 2
                    continue
                }
            }

            // Kana single char
            val single = KANA_SINGLE[hiraChar]
            if (single != null) {
                sb.append(single)
                i++
                continue
            }

            // Non-ASCII Cyrillic/Greek/Hanzi fallback via ICU when available
            if (code > 0x024F && !isCommonPunctuation(ch)) {
                val icuConverted = runCatching {
                    icuTransliterator?.transliterate(ch.toString())
                }.getOrNull()
                if (!icuConverted.isNullOrBlank() && icuConverted != ch.toString()) {
                    sb.append(icuConverted).append(' ')
                } else {
                    sb.append(ch)
                }
            } else {
                sb.append(ch)
            }
            i++
        }

        val cleaned = sb.toString()
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned.takeIf { it.isNotBlank() && it != text.trim() }
    }

    private fun isCommonPunctuation(ch: Char): Boolean {
        return ch in ' '..'~' || ch in "—–…•·‘’“”♪♫★☆"
    }
}
