package ru.n08i40k.recap.core.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TokenizerTest {
    @Test
    fun normalizesCaseAndYo() {
        assertEquals(listOf("еще", "кто-нибудь", "don't"), Tokenizer.tokenize("Ещё кто-нибудь DON’T").words)
    }

    @Test
    fun dropsTokensWithDigitsAndLongOnes() {
        assertEquals(
            listOf("пароль", "вот"),
            Tokenizer.tokenize("пароль qwerty123 вот ${"a".repeat(40)} snake_case").words
        )
    }

    @Test
    fun nonWordRangesSplitPhrases() {
        val tokens = Tokenizer.tokenize("смотри example.com тут", listOf(7..17))

        assertEquals(listOf(listOf("смотри"), listOf("тут")), tokens.segments)
    }

    @Test
    fun rangesOutsideTextAreSafe() {
        assertEquals(listOf("да"), Tokenizer.tokenize("да", listOf(5..90)).words)
    }

    @Test
    fun punctuationSplitsPhrases() {
        assertEquals(
            listOf(listOf("привет"), listOf("как", "дела")),
            Tokenizer.tokenize("Привет, как дела?").segments
        )
    }

    @Test
    fun unspacedScriptsAreSkipped() {
        assertEquals(listOf("hello"), Tokenizer.tokenize("你好 hello").words)
    }

    @Test
    fun recognizesTone() {
        val tone = MessageTone()

        assertTrue(tone.isLaugh("ахахах", listOf("ахахах")))
        assertTrue(tone.isLaugh("ну да)))", listOf("ну", "да")))
        assertTrue(tone.isLaugh("ахвхахв", listOf("ахвхахв")))
        assertFalse(tone.isLaugh("хата запах", listOf("хата", "запах")))
        assertFalse(tone.isProfane(listOf("учеба", "хулиган", "небо", "побег", "употреблять", "команда", "плохую", "сухую", "тихую")))
        assertTrue(tone.isShouting("ЧТО ЭТО"))
        assertFalse(tone.isShouting("ОК"))
    }

    @Test
    fun extractsDomains() {
        assertEquals("example.com", Links.domainOf("https://www.Example.com/path?q=1"))
        assertEquals("t.me", Links.domainOf("t.me/durov"))
        assertEquals(null, Links.domainOf("tg://resolve?domain=x"))
    }

    @Test
    fun vocabularyEstimateSurvivesMerge() {
        val first = VocabularySketch()
        val second = VocabularySketch()

        for (index in 0 until 6000)
            first.add("word$index")

        for (index in 4000 until 10000)
            second.add("word$index")

        first.merge(second.toHashes())

        assertEquals(10000.0, first.estimate().toDouble(), 1500.0)
    }
}