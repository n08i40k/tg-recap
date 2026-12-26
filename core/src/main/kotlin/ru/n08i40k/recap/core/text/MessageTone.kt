package ru.n08i40k.recap.core.text

class MessageTone {
    private companion object {
        const val MIN_CAPS_LETTERS = 5

        val LAUGH_WORD = Regex(
            "(?=(.*х){2})(?=.*[ахпв]{3})[ахпвзщъы]*а[ахпвзщъы]*|[хп]{4,}|(хе|хи|хы){2,}х?|хех|лол|кек|ржу|ору|(ha|he){2,}h?|lol|lmao|rofl"
        )

        val PROFANITY = Regex(
            "бля(?!шк).*|.*пизд.*|(на|по|о|а|до|ни|за|от|при|вы|рас|пере)?ху[йеяию].*|еб[аулионе].*|" +
                    "(за|вы|на|по|у|от|до|съ|подъ|разъ|про|пере|въ|объ|долбо)еб.*|" +
                    "сук[аиоуе]|сучк[аиуе].*|муда.*|мудил.*|пид[ао]?р.*|г[ао]ндон.*|" +
                    "(mother)?fuck.*|(bull)?shit.*|bitch.*|asshole.*"
        )

        val LAUGH_MARKS = listOf(")))", "😂", "🤣")
    }

    // одни и те же слова повторяются тысячи раз, а каждая проверка создаёт нативный Matcher
    private val laughWords = HashMap<String, Boolean>()
    private val profaneWords = HashMap<String, Boolean>()

    fun isLaugh(text: String, words: List<String>): Boolean =
        words.any { word -> laughWords.getOrPut(word) { LAUGH_WORD.matches(word) } }
                || LAUGH_MARKS.any { it in text }

    fun isProfane(words: List<String>): Boolean =
        words.any { word -> profaneWords.getOrPut(word) { PROFANITY.matches(word) } }

    fun isShouting(text: String): Boolean {
        val letters = text.filter { it.isLetter() }

        return letters.length >= MIN_CAPS_LETTERS && letters.none { it.isLowerCase() }
                && letters.any { it.isUpperCase() }
    }
}