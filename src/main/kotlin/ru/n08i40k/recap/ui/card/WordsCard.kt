package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import ru.n08i40k.recap.core.report.TermStats
import ru.n08i40k.recap.i18n.Strings
import kotlin.math.exp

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

        private const val LANDED_SCALE = 0.52f
        private const val CHARGED_SCALE = 0.86f
        private const val TREMBLE = 2.6f
        private const val COUNT_SHARE = 0.44f
        private const val MIN_COUNT_SIZE = 26f

        private val PLACES = listOf(
            Place(centerX = 180f, centerY = 336f, maxSize = 112f, maxWidth = 286f, rotation = -5f, countSide = 1f),
            Place(centerX = 232f, centerY = 566f, maxSize = 50f, maxWidth = 178f, rotation = -4f, countSide = -1f),
            Place(centerX = 122f, centerY = 474f, maxSize = 48f, maxWidth = 178f, rotation = 5f, countSide = 1f),
            Place(centerX = 246f, centerY = 214f, maxSize = 43f, maxWidth = 168f, rotation = 4f, countSide = -1f),
            Place(centerX = 104f, centerY = 142f, maxSize = 43f, maxWidth = 150f, rotation = -4f, countSide = 1f)
        )

        fun create(environment: CardEnvironment): WordsCard? =
            environment.report.text.favoriteWords
                .take(PLACES.size)
                .takeIf { it.isNotEmpty() }
                ?.let { WordsCard(environment, it) }
    }

    private class Place(
        val centerX: Float,
        val centerY: Float,
        val maxSize: Float,
        val maxWidth: Float,
        val rotation: Float,
        val countSide: Float,
    )

    override val key = "words"
    override val palette = environment.palette.plain()

    private val labels = environment.labels
    private val colors = environment.palette.sticker
    private val growthStart = FIRST_SLAP + words.size * SLAP_INTERVAL + GROWTH_PAUSE

    private val words = words.mapIndexed(::Word)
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

    private inner class Word(rank: Int, private val stats: TermStats) {
        private val order = PLACES.size - 1 - rank

        val isMain = rank == 0
        val place = PLACES[rank]
        val slap = Slap(FIRST_SLAP + order.coerceAtMost(4) * SLAP_INTERVAL)

        val charge = Charge(
            growthStart + order * GROWTH_INTERVAL,
            if (isMain) MAIN_GROWTH_SECONDS else GROWTH_SECONDS
        )

        val size = minOf(
            place.maxSize,
            place.maxWidth / textPaint(100f, 0, CardFonts.display).measureText(stats.term) * 100f
        )

        private val color = when {
            isMain -> colors.vivid
            rank % 2 == 1 -> colors.deep
            else -> colors.muted
        }

        val sticker = Sticker(listOf(stats.term), size, color, colors.die)

        private val countSize = maxOf(MIN_COUNT_SIZE, size * COUNT_SHARE)
        private var countValue = -1
        private var count = sticker

        fun countAt(progress: Float): Sticker {
            val value = (stats.count * progress * progress).toInt().coerceAtLeast(1)

            if (value != countValue) {
                countValue = value
                count = Sticker(
                    listOf(labels.number(value)),
                    countSize,
                    if (isMain) colors.deep else colors.vivid,
                    colors.die
                )
            }

            return count
        }
    }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time

        title.draw(canvas, time)
        words.drop(1).asReversed().forEach { drawWord(canvas, it, time, frame.tilt) }

        pen.shockwave(canvas, 180f, 336f, 270f, Span(finale, 0.7f).at(time), palette.accent)
        drawWord(canvas, words.first(), time, frame.tilt)
    }

    private fun drawWord(canvas: Canvas, word: Word, time: Float, tilt: Float) {
        if (!word.slap.isVisible(time))
            return

        val place = word.place
        val progress = word.charge.progressAt(time)
        val isCharged = time >= word.charge.end
        val kick = word.charge.kickAt(time)

        val scale = when {
            progress <= 0f -> LANDED_SCALE * word.slap.scaleAt(time)
            isCharged -> lerp(CHARGED_SCALE, 1f, springAt(time - word.charge.end + 1e-4f, 9f, 20f))
            else -> lerp(LANDED_SCALE, CHARGED_SCALE, Easing.smooth(progress)) * (1 + kick)
        }

        val tremble = if (isCharged) 0f else TREMBLE * progress * progress

        val push =
            if (time > finale && !word.isMain)
                0.05f * exp(-6f * (time - finale)) * noise((time - finale) * 24f + 1.4f)
            else
                0f

        val x = place.centerX + tremble * noise(time * 47f + place.centerX) + (place.centerX - 180f) * push
        val y = place.centerY + tremble * noise(time * 52f + place.centerY) + (place.centerY - 336f) * push
        val rotation = place.rotation + tremble * noise(time * 39f + word.size) + tilt * 1.5f

        word.sticker.draw(canvas, x, y, rotation, scale, word.slap.liftAt(time))

        if (progress > 0f)
            word.countAt(progress).draw(
                canvas,
                x + place.countSide * minOf(word.sticker.width / 2 * scale, 128f) * 0.82f,
                y + word.size * (if (word.isMain) 0.64f else 0.78f) * scale,
                -place.rotation * 0.7f,
                scale * (1 + kick)
            )
    }
}