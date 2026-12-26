package ru.n08i40k.recap.ui.card.pair

import android.graphics.Canvas
import ru.n08i40k.recap.core.report.PairReport
import ru.n08i40k.recap.core.report.TermStats
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.CardEnvironment
import ru.n08i40k.recap.ui.card.CardFonts
import ru.n08i40k.recap.ui.card.CardFrame
import ru.n08i40k.recap.ui.card.Charge
import ru.n08i40k.recap.ui.card.HapticBeat
import ru.n08i40k.recap.ui.card.Label
import ru.n08i40k.recap.ui.card.LetterMotions
import ru.n08i40k.recap.ui.card.Slap
import ru.n08i40k.recap.ui.card.Span
import ru.n08i40k.recap.ui.card.WordPlace
import ru.n08i40k.recap.ui.card.WordSticker
import ru.n08i40k.recap.ui.card.placed

internal class PairWordsCard private constructor(
    environment: CardEnvironment,
    pair: PairReport,
    mine: List<TermStats>,
    theirs: List<TermStats>
) : PairCard(environment, pair) {
    companion object {
        private const val WORDS_PER_SIDE = 3
        private const val FIRST_SLAP = 0.4f
        private const val SLAP_INTERVAL = 0.18f
        private const val FIRST_CHARGE = 1.9f
        private const val CHARGE_INTERVAL = 0.36f
        private const val CHARGE_SECONDS = 1.5f
        private const val MAIN_CHARGE_SECONDS = 2f

        private val CENTER =
            WordPlace(centerX = 180f, centerY = 326f, maxSize = 84f, maxWidth = 290f, rotation = -4f, countSide = 1f)

        private val MY_PLACES = listOf(
            WordPlace(centerX = 122f, centerY = 132f, maxSize = 60f, maxWidth = 176f, rotation = -5f, countSide = -1f),
            WordPlace(centerX = 258f, centerY = 188f, maxSize = 52f, maxWidth = 156f, rotation = 4f, countSide = 1f),
            WordPlace(centerX = 100f, centerY = 232f, maxSize = 46f, maxWidth = 136f, rotation = 4f, countSide = -1f)
        )

        private val THEIR_PLACES = listOf(
            WordPlace(centerX = 254f, centerY = 440f, maxSize = 64f, maxWidth = 168f, rotation = -4f, countSide = 1f),
            WordPlace(centerX = 98f, centerY = 474f, maxSize = 54f, maxWidth = 136f, rotation = 5f, countSide = -1f),
            WordPlace(centerX = 232f, centerY = 548f, maxSize = 48f, maxWidth = 160f, rotation = -3f, countSide = 1f)
        )

        fun create(environment: CardEnvironment, pair: PairReport): PairWordsCard? {
            val common = pair.commonWords.firstOrNull()?.term
            val mine = pair.mine.text.favoriteWords.filter { it.term != common }.take(WORDS_PER_SIDE)
            val theirs = pair.theirs.text.favoriteWords.filter { it.term != common }.take(WORDS_PER_SIDE)

            return if (mine.isNotEmpty() && theirs.isNotEmpty())
                PairWordsCard(environment, pair, mine, theirs)
            else
                null
        }
    }

    override val key = "words"
    override val palette = environment.palette.plain()

    private val stickers = environment.palette.sticker
    private val sideWords = arrange(mine, theirs)

    private val common = pair.commonWords.firstOrNull()?.let {
        WordSticker(
            it.term,
            it.total,
            CENTER,
            Slap(FIRST_SLAP + sideWords.size * SLAP_INTERVAL),
            Charge(FIRST_CHARGE + sideWords.size * CHARGE_INTERVAL - 0.4f, MAIN_CHARGE_SECONDS),
            stickers.deep,
            stickers.deep,
            stickers.die,
            isMain = true,
            formatCount = labels::number
        )
    }

    private val words = sideWords + listOfNotNull(common)
    private val finale = words.last().charge.end

    override val settledAt = finale + 1f
    override val hapticBeats =
        (words.map { HapticBeat(it.slap.landsAt, 0.4f) } +
                words.dropLast(1).map { HapticBeat(it.charge.end, 0.5f) } +
                words.last().charge.beats)
            .sortedBy { it.time }

    private val title =
        title(Strings.title_pair_words_lead(), Strings.title_pair_words_main(), LetterMotions.blastedAt(finale))

    private val commonLegend = Label(Strings.card_pair_words_common(), 17f, palette.text, CardFonts.regular)

    override val description =
        "${Strings.title_pair_words_lead()} ${Strings.title_pair_words_main()}. " +
                "${Strings.pair_you()}: ${mine.joinToString { it.term }}. $peerName: ${theirs.joinToString { it.term }}"

    private fun arrange(mine: List<TermStats>, theirs: List<TermStats>): List<WordSticker> {
        val placed = mine.mapIndexed { index, word -> Triple(word, MY_PLACES[index], colors.stickerMine) } +
                theirs.mapIndexed { index, word -> Triple(word, THEIR_PLACES[index], colors.stickerTheirs) }

        return placed
            .sortedBy { (word) -> word.count }
            .mapIndexed { order, (word, place, color) ->
                WordSticker(
                    word.term,
                    word.count,
                    place,
                    Slap(FIRST_SLAP + order * SLAP_INTERVAL),
                    Charge(FIRST_CHARGE + order * CHARGE_INTERVAL, CHARGE_SECONDS),
                    color,
                    stickers.deep,
                    stickers.die,
                    isMain = false,
                    formatCount = labels::number
                )
            }
    }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time

        title.draw(canvas, time)
        sideWords.forEach { it.draw(canvas, time, frame.tilt, finale) }

        pen.shockwave(canvas, 180f, 326f, 270f, Span(finale, 0.7f).at(time), palette.accent)
        common?.draw(canvas, time, frame.tilt, finale)

        val alpha = Span(0.4f, 0.3f).at(time)
        val x = drawLegend(canvas, 627f, alpha, colors.stickerMine, colors.stickerTheirs)

        if (common != null) {
            pen.circle(canvas, x + 7f, 621.5f, 7.5f, stickers.die, alpha)
            pen.circle(canvas, x + 7f, 621.5f, 5.5f, stickers.deep, alpha)
            commonLegend.draw(canvas, x + 20f, 627f, alpha)
        }
    }
}