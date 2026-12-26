package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.graphics.Paint
import ru.n08i40k.recap.core.palette.CardTone
import ru.n08i40k.recap.core.report.TermStats
import ru.n08i40k.recap.i18n.Strings
import kotlin.math.pow

internal class MonthWordsCard private constructor(
    environment: CardEnvironment,
    words: List<Pair<Int, TermStats>>
) : RecapCard(environment) {
    companion object {
        private const val MAX_MONTHS = 12
        private const val MIN_MONTHS = 4

        private const val LIST_TOP = 98f
        private const val LIST_HEIGHT = 540f
        private const val MIN_SIZE = 32f
        private const val MAX_SIZE = 96f
        private const val LINE_SHARE = 0.9f
        private const val WORD_WIDTH = 232f

        private const val FIRST_LINE = 0.4f
        private const val LINE_INTERVAL = 0.2f

        fun create(environment: CardEnvironment): MonthWordsCard? =
            environment.report.text.wordByMonth
                .toList()
                .sortedBy { it.first }
                .takeLast(MAX_MONTHS)
                .takeIf { it.size >= MIN_MONTHS }
                ?.let { MonthWordsCard(environment, it) }
    }

    override val key = "month_words"
    override val palette = environment.palette.solid(CardTone.ACCENT)

    private val labels = environment.labels
    private val title =
        title(Strings.title_month_words_lead(), Strings.title_month_words_main(), LetterMotions.risen)

    private val lines = arrange(words)

    override val settledAt = FIRST_LINE + words.size * LINE_INTERVAL + 1.2f
    override val hapticBeats = words.indices.map { HapticBeat(FIRST_LINE + it * LINE_INTERVAL + 0.15f, 0.25f) }

    override val description =
        words.joinToString { (month, word) -> "${labels.monthName(month)}: ${word.term}" }

    private inner class Line(
        val index: Int,
        month: Int,
        word: TermStats,
        val top: Float,
        val height: Float,
        size: Float
    ) {
        private val paint = textPaint(size, palette.text, CardFonts.display).apply {
            val width = measureText(word.term)

            if (width > WORD_WIDTH)
                textScaleX = maxOf(WORD_WIDTH / width, 0.72f)

            val squeezedWidth = measureText(word.term)

            if (squeezedWidth > WORD_WIDTH)
                textSize = size * WORD_WIDTH / squeezedWidth
        }

        private val term = word.term
        private val baseline = height * 0.77f

        private val month = Label(
            labels.brieflyMonth(month),
            16f,
            palette.text,
            CardFonts.regular,
            Paint.Align.RIGHT
        )

        private val count =
            Label("×${labels.number(word.count)}", 20f, palette.text, align = Paint.Align.RIGHT, maxWidth = 60f)

        fun draw(canvas: Canvas, time: Float) {
            val progress = Easing.outCubic(Span(FIRST_LINE + index * LINE_INTERVAL, 0.6f).at(time))

            if (progress <= 0f)
                return

            canvas.save()
            canvas.clipRect(0f, top - height * 0.1f, STAGE_WIDTH, top + height + height * 0.16f)
            canvas.drawText(term, SIDE, top + baseline + (1 - progress) * height * 1.3f, paint)
            canvas.restore()

            count.draw(canvas, STAGE_WIDTH - SIDE, top + baseline, progress)
            month.draw(canvas, STAGE_WIDTH - SIDE - count.width - 7f, top + baseline, progress * 0.85f)
        }
    }

    private fun arrange(words: List<Pair<Int, TermStats>>): List<Line> {
        val min = words.minOf { it.second.count }
        val max = words.maxOf { it.second.count }

        val sizes = words.map { (_, word) ->
            val share = (word.count - min) / (max - min).coerceAtLeast(1).toFloat()
            lerp(MIN_SIZE, MAX_SIZE, share.pow(0.8f))
        }

        val scale = (LIST_HEIGHT / sizes.sumOf { it * LINE_SHARE.toDouble() }.toFloat()).coerceAtMost(1.25f)
        var top = LIST_TOP

        return words.mapIndexed { index, (month, word) ->
            val size = sizes[index] * scale
            val height = size * LINE_SHARE

            Line(index, month, word, top, height, size).also { top += height }
        }
    }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        title.draw(canvas, frame.time)
        lines.forEach { it.draw(canvas, frame.time) }
    }
}
