package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.graphics.Paint
import ru.n08i40k.recap.core.report.TextStats
import ru.n08i40k.recap.i18n.Strings
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

internal enum class Tone {
    QUESTION,
    LAUGH,
    PROFANE,
    EDITED,
    SHOUTING;

    val label: String
        get() = when (this) {
            QUESTION -> Strings.card_tone_questions()
            LAUGH -> Strings.card_tone_laughs()
            PROFANE -> Strings.card_tone_profane()
            EDITED -> Strings.card_tone_edited()
            SHOUTING -> Strings.card_tone_shouting()
        }

    fun countIn(text: TextStats): Int =
        when (this) {
            QUESTION -> text.questions
            LAUGH -> text.laughs
            PROFANE -> text.profane
            EDITED -> text.edited
            SHOUTING -> text.shouting
        }
}

internal class ToneFigure(
    private val tone: Tone,
    private val ink: Int,
    private val strikeColor: Int,
    phrasing: Phrasing,
    private val pen: Pen
) {
    companion object {
        const val HEIGHT = 68f

        private const val DUST_COUNT = 640
    }

    private val laugh = phrasing.pick("tone.laugh", Strings.card_tone_laugh_sample())
    private val shout = phrasing.pick("tone.shout", Strings.card_tone_shout_sample())

    private val editPaint = textPaint(34f, ink, CardFonts.regular)
    private val figurePaint = textPaint(40f, ink, CardFonts.display)
        .apply { textAlign = Paint.Align.CENTER }
    private val notePaint = textPaint(12f, ink, CardFonts.regular)
        .apply { textAlign = Paint.Align.RIGHT }

    fun draw(canvas: Canvas, seconds: Float, time: Float, focus: Float) =
        when (tone) {
            Tone.QUESTION -> drawQuestions(canvas, seconds, time)
            Tone.LAUGH -> drawLaugh(canvas, seconds, time, focus)
            Tone.PROFANE -> drawSpoiler(canvas, time, focus)
            Tone.EDITED -> drawEdit(canvas, seconds)
            Tone.SHOUTING -> drawShout(canvas, seconds, time)
        }

    private fun drawQuestions(canvas: Canvas, seconds: Float, time: Float) {
        figurePaint.textSize = 74f

        for (index in 0..4) {
            val scale = springAt(seconds - 0.2f - index * 0.09f, 8f, 14f)

            if (scale <= 0f)
                continue

            figurePaint.color = withAlpha(ink, 0.35f + index * 0.16f)

            canvas.placed(
                (index - 2) * 29f,
                (index % 2) * 8f,
                (index - 2) * 8f + sin(time * 2 + index) * 4f,
                scale
            ) { canvas.drawText("?", 0f, 27f, figurePaint) }
        }
    }

    private fun drawLaugh(canvas: Canvas, seconds: Float, time: Float, focus: Float) {
        val step = 146f / laugh.length

        figurePaint.textSize = 38f
        figurePaint.color = ink

        for (index in laugh.indices.take((seconds / 0.09f).toInt().coerceAtLeast(0))) {
            val jump = abs(sin(time * 7 - index * 0.55f)) * lerp(5f, 16f, focus)

            canvas.drawText(
                laugh[index].toString(),
                (index - (laugh.length - 1) / 2f) * step,
                14f - jump,
                figurePaint
            )
        }
    }

    private fun drawSpoiler(canvas: Canvas, time: Float, focus: Float) {
        val grain = lerp(1f, 0.7f, focus)

        for (index in 0 until DUST_COUNT) {
            val life = time * (0.5f + scatter(index + 9) * 0.9f) + scatter(index)
            val cycle = life.toInt()
            val age = life - cycle

            val x = -74f + scatter(index * 3 + cycle) * 148f + noise(time + index) * 4f
            val y = -22f + scatter(index * 7 + cycle) * 44f + noise(time * 1.3f + index) * 3f

            pen.circle(
                canvas,
                x,
                y,
                (0.6f + scatter(index + 2) * 0.7f) * grain,
                ink,
                sin(age * PI.toFloat()) * 0.95f
            )
        }
    }

    private fun drawEdit(canvas: Canvas, seconds: Float) {
        val before = Strings.card_tone_edit_before()
        val after = Strings.card_tone_edit_after()
        val fixed = ((seconds - 0.9f) / 0.2f).coerceIn(0f, 1f)
        val paint = editPaint

        paint.color = withAlpha(ink, 1 - fixed)

        val width = paint.measureText(before)
        canvas.drawText(before, -width / 2, 8f, paint)

        val strike = ((seconds - 0.45f) / 0.25f).coerceIn(0f, 1f)

        if (fixed < 1f && strike > 0f)
            pen.line(
                canvas,
                -width / 2,
                -2f,
                -width / 2 + width * strike,
                -2f,
                3f,
                strikeColor,
                1 - fixed
            )

        paint.color = withAlpha(ink, fixed)
        canvas.drawText(after, -paint.measureText(after) / 2, 8f, paint)

        notePaint.color = withAlpha(ink, fixed * 0.75f)
        canvas.drawText(Strings.card_tone_edit_mark(), 70f, 28f, notePaint)
    }

    private fun drawShout(canvas: Canvas, seconds: Float, time: Float) {
        val shake = exp(-1.1f * seconds.coerceAtLeast(0f)) * 6f + 0.35f

        figurePaint.textSize = 48f
        figurePaint.color = ink

        canvas.drawText(
            shout,
            noise(time * 60) * shake,
            17f + noise(time * 70) * shake,
            figurePaint
        )
    }
}

internal class BandLayout(
    private val starts: List<Float>,
    private val interval: Float,
    private val minHeight: Float
) {
    companion object {
        const val GROWTH_SECONDS = 0.5f
    }

    class Slot(val top: Float, val height: Float, val focus: Float)

    private fun growthAt(start: Float, time: Float): Float =
        Easing.inOut(Span(start, GROWTH_SECONDS).at(time))

    // раскрытая полоса забирает только то, что остаётся после читаемого минимума остальных
    fun slotsAt(time: Float, top: Float, totalHeight: Float): List<Slot> {
        val growths = starts.map { growthAt(it, time) }

        val focuses = starts.mapIndexed { index, start ->
            val nextGrowth = growths.getOrNull(index + 1)
                ?: growthAt(start + interval, time)

            growths[index] * (1 - nextGrowth)
        }

        val minHeight = minOf(minHeight, totalHeight / starts.size)
        val spareHeight = totalHeight - minHeight * growths.sum()
        val totalGrowth = growths.sum().coerceAtLeast(1e-4f)
        val totalFocus = focuses.sum().coerceIn(1e-4f, 1f)
        var slotTop = top

        return starts.indices.map { index ->
            val share = growths[index] / totalGrowth * (1 - totalFocus) + focuses[index]
            val height = minHeight * growths[index] + spareHeight * share

            Slot(slotTop, height, focuses[index]).also { slotTop += height }
        }
    }
}
