package ru.n08i40k.recap.core.palette

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecapPaletteTest {
    private fun argb(rgb: Int) = 0xFF shl 24 or rgb

    private fun theme(background: Int, accent: Int, bubble: Int = accent) =
        ThemeColors(argb(background), argb(accent), argb(bubble), argb(0x3390EC))

    private val themes = mapOf(
        "light" to theme(0xFFFFFF, 0x3390EC, 0xEFFDDE),
        "dark" to theme(0x17212B, 0x5EB5F7, 0x2B5278),
        "black" to theme(0x000000, 0x3E88F6),
        "gray" to theme(0x1C1C1C, 0x9A9A9A, 0x333333),
        "acid" to theme(0x00FF00, 0xFF00FF, 0xFFFF00),
        "beige" to theme(0xF3EADB, 0xB98A4E),
        "middle" to theme(0x777777, 0xFF3300)
    )

    @Test
    fun convertsThereAndBack() {
        for (color in listOf(0x3390EC, 0xFFFFFF, 0x000000, 0xFF00FF, 0x17212B))
            assertEquals(argb(color), Oklch.of(argb(color)).toArgb())
    }

    @Test
    fun textIsReadableInEveryTheme() {
        for ((name, theme) in themes) {
            for (shift in 0 until 360 step 15) {
                val card = RecapPalette(theme).card(shift.toDouble())

                fun check(text: Int, backgrounds: List<Int>, contrast: Double) =
                    backgrounds.forEach {
                        val actual = Oklch.contrast(text, it)
                        assertTrue("$name $shift: $actual", actual >= contrast)
                    }

                check(card.text, card.gradient, 4.5)
                check(card.secondaryText, card.gradient, 4.5)
                check(card.accent, card.gradient, 4.5)
                check(card.surfaceText, listOf(card.surface, card.surfaceHighlight), 4.5)
                check(card.surfaceSecondaryText, listOf(card.surface, card.surfaceHighlight), 4.5)
                check(card.surfaceAccent, listOf(card.surface, card.surfaceHighlight), 4.5)
                check(card.onOutBubble, listOf(card.outBubble), 3.0)
                check(card.onEmblem, listOf(card.emblemEdge), 4.5)
            }
        }
    }

    @Test
    fun pairColorsAreReadableAndDistinct() {
        for ((name, theme) in themes) {
            val palette = RecapPalette(theme)
            val pair = palette.pair

            for (color in listOf(pair.mine, pair.theirs)) {
                assertTrue(name, Oklch.contrast(pair.ink, color) >= 4.5)
                assertTrue(name, Oklch.contrast(color, palette.plain().gradient.first()) >= 3.0)
            }

            for (color in listOf(pair.stickerMine, pair.stickerTheirs))
                assertTrue(name, Oklch.contrast(color, palette.sticker.die) >= 4.5)

            assertTrue(name, pair.mine != pair.theirs)
        }
    }

    @Test
    fun solidCardsAreReadableInEveryTheme() {
        for ((name, theme) in themes) {
            for (tone in CardTone.entries) {
                val card = RecapPalette(theme).solid(tone)

                for (text in listOf(card.text, card.secondaryText, card.accent)) {
                    val actual = Oklch.contrast(text, card.gradient.first())
                    assertTrue("$name $tone: $actual", actual >= 4.5)
                }

                assertTrue(Oklch.contrast(card.onAccent, card.accent) >= 4.5)
            }
        }
    }

    @Test
    fun grayThemeTakesFallbackHue() {
        val card = RecapPalette(themes.getValue("gray")).card(0.0)

        assertEquals(Oklch.of(argb(0x3390EC)).hue, Oklch.of(card.outBubble).hue, 6.0)
    }
}
