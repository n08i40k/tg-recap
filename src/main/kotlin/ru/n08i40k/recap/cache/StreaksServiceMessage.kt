package ru.n08i40k.recap.cache

object StreaksServiceMessage {
    private const val PREFIX = "tg-streaks:"

    // невидимые символы, которыми tg-streaks кодирует служебные данные внутри обычного текста
    private const val MARKER = 0x2063
    private val ALPHABET = intArrayOf(0x200B, 0x200C, 0x200D, 0x2060)

    private val HIDDEN_PREFIX = buildString {
        append(MARKER.toChar())

        for (byte in PREFIX.toByteArray()) {
            for (shift in 6 downTo 0 step 2)
                append(ALPHABET[(byte.toInt() shr shift) and 0b11].toChar())
        }
    }

    fun matches(text: String): Boolean =
        text.startsWith(PREFIX) || HIDDEN_PREFIX in text
}
