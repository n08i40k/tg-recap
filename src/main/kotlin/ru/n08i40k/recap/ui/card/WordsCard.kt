package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import ru.n08i40k.recap.core.report.TermStats
import ru.n08i40k.recap.i18n.Strings

internal class WordsCard private constructor(
    environment: CardEnvironment,
    words: List<TermStats>
) : RecapCard(environment) {
    companion object {
        private const val FIRST_SLAP = 0.4f
        private const val SLAP_INTERVAL = 0.2f
        private const val GROWTH_PAUSE = 0.45f
        private const val GROWTH_INTERVAL = 0.45f
        private const val GROWTH_SECONDS = 1.5f
        private const val MAIN_GROWTH_SECONDS = 2.2f

        private val PLACES = listOf(
            WordPlace(centerX = 180f, centerY = 336f, maxSize = 112f, maxWidth = 286f, rotation = -5f, countSide = 1f),
            WordPlace(centerX = 232f, centerY = 566f, maxSize = 50f, maxWidth = 178f, rotation = -4f, countSide = -1f),
            WordPlace(centerX = 122f, centerY = 474f, maxSize = 48f, maxWidth = 178f, rotation = 5f, countSide = 1f),
            WordPlace(centerX = 246f, centerY = 214f, maxSize = 43f, maxWidth = 168f, rotation = 4f, countSide = -1f),
            WordPlace(centerX = 104f, centerY = 142f, maxSize = 43f, maxWidth = 150f, rotation = -4f, countSide = 1f)
        )

        fun create(environment: CardEnvironment): WordsCard? =
            environment.report.text.favoriteWords
                .take(PLACES.size)
                .takeIf { it.isNotEmpty() }
                ?.let { WordsCard(environment, it) }
    }

    override val key = "words"
    override val palette = environment.palette.plain()

    private val labels = environment.labels
    private val colors = environment.palette.sticker
    private val growthStart = FIRST_SLAP + words.size * SLAP_INTERVAL + GROWTH_PAUSE

    private val words = words.mapIndexed(::createWord)
    private val finale = this.words.first().charge.end

    override val settledAt = finale + 0.9f
    override val hapticBeats =
        (this.words.map { HapticBeat(it.slap.landsAt, 0.4f) } +
                this.words.drop(1).map { HapticBeat(it.charge.end, 0.6f) } +
                this.words.first().charge.beats)
            .sortedBy { it.time }

    private val title =
        title(Strings.title_words_lead(), Strings.title_words_main(), LetterMotions.blastedAt(finale))

    override val description =
        "${Strings.title_words_lead()} ${Strings.title_words_main()}: " +
                words.joinToString { "${it.term}, ${labels.number(it.count)}" }

    private fun createWord(rank: Int, stats: TermStats): WordSticker {
        val order = PLACES.size - 1 - rank
        val isMain = rank == 0

        return WordSticker(
            stats.term,
            stats.count,
            PLACES[rank],
            Slap(FIRST_SLAP + order.coerceAtMost(4) * SLAP_INTERVAL),
            Charge(
                growthStart + order * GROWTH_INTERVAL,
                if (isMain) MAIN_GROWTH_SECONDS else GROWTH_SECONDS
            ),
            color = when {
                isMain -> colors.vivid
                rank % 2 == 1 -> colors.deep
                else -> colors.muted
            },
            countColor = if (isMain) colors.deep else colors.vivid,
            die = colors.die,
            isMain = isMain,
            formatCount = labels::number
        )
    }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time

        title.draw(canvas, time)
        words.drop(1).asReversed().forEach { it.draw(canvas, time, frame.tilt, finale) }

        pen.shockwave(canvas, 180f, 336f, 270f, Span(finale, 0.7f).at(time), palette.accent)
        words.first().draw(canvas, time, frame.tilt, finale)
    }
}
