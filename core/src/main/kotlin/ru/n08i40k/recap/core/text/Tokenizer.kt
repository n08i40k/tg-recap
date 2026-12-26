package ru.n08i40k.recap.core.text

import java.util.Locale

class TextTokens(
    val segments: List<List<String>>
) {
    val words: List<String>
        get() = segments.flatten()
}

object Tokenizer {
    private const val MAX_WORD_LENGTH = 24

    private const val INNER_CHARS = "'’-"

    // слова в этих письменностях не разделяются пробелами
    private val UNSPACED_SCRIPTS = setOf(
        Character.UnicodeScript.HAN,
        Character.UnicodeScript.HIRAGANA,
        Character.UnicodeScript.KATAKANA,
        Character.UnicodeScript.THAI,
        Character.UnicodeScript.LAO,
        Character.UnicodeScript.KHMER,
        Character.UnicodeScript.MYANMAR
    )

    fun tokenize(text: String, nonWordRanges: List<IntRange> = emptyList()): TextTokens {
        val chars = text.toCharArray()

        for (range in nonWordRanges) {
            for (index in range.first.coerceAtLeast(0)..range.last.coerceAtMost(chars.lastIndex))
                chars[index] = '\n'
        }

        val segments = ArrayList<List<String>>()
        var segment = ArrayList<String>()
        var index = 0

        fun closeSegment() {
            if (segment.isNotEmpty())
                segments.add(segment)

            segment = ArrayList()
        }

        while (index < chars.size) {
            if (!isTokenChar(chars, index)) {
                if (chars[index] != ' ')
                    closeSegment()

                index++
                continue
            }

            val start = index

            while (index < chars.size && isTokenChar(chars, index))
                index++

            val word = normalize(String(chars, start, index - start))

            if (word != null)
                segment.add(word)
            else
                closeSegment()
        }

        closeSegment()

        return TextTokens(segments)
    }

    private fun isTokenChar(chars: CharArray, index: Int): Boolean {
        val char = chars[index]

        if (char.isLetterOrDigit() || char == '_')
            return true

        return char in INNER_CHARS
                && index > 0
                && index < chars.lastIndex
                && chars[index - 1].isLetter()
                && chars[index + 1].isLetter()
    }

    private fun normalize(token: String): String? {
        if (token.length > MAX_WORD_LENGTH)
            return null

        if (token.any { it.isDigit() || it == '_' })
            return null

        if (token.any { Character.UnicodeScript.of(it.code) in UNSPACED_SCRIPTS })
            return null

        return token
            .lowercase(Locale.ROOT)
            .replace('ё', 'е')
            .replace('’', '\'')
    }
}
