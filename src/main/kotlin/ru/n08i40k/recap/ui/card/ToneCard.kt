package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.graphics.Paint
import ru.n08i40k.recap.i18n.Strings
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

internal class ToneCard private constructor(
    environment: CardEnvironment,
    tones: List<Pair<Tone, Int>>
) : RecapCard(environment) {
    private enum class Tone {
        QUESTION,
        LAUGH,
        PROFANE,
        EDITED,
        SHOUTING,
    }

    companion object {
        private const val MIN_BANDS = 3
        private const val MIN_COUNT = 5

        private const val BANDS_TOP = 92f
        private const val FIRST_BAND = 0.35f
        private const val BAND_INTERVAL = 1.25f
        private const val GROWTH_SECONDS = 0.5f
        private const val MIN_BAND_HEIGHT = 86f
        private const val FOCUS_TEXT_HEIGHT = 150f
        private const val FIGURE_HEIGHT = 68f

        private const val DUST_COUNT = 640

        fun create(environment: CardEnvironment): ToneCard? {
            val text = environment.report.text

            return listOf(
                Tone.QUESTION to text.questions,
                Tone.LAUGH to text.laughs,
                Tone.PROFANE to text.profane,
                Tone.EDITED to text.edited,
                Tone.SHOUTING to text.shouting
            )
                .filter { it.second >= MIN_COUNT }
                .sortedByDescending { it.second }
                .takeIf { it.size >= MIN_BANDS }
                ?.let { ToneCard(environment, it) }
        }
    }

    override val key = "tone"
    override val palette = environment.palette.plain()

    private val labels = environment.labels
    private val title =
        title(Strings.title_tone_lead(), Strings.title_tone_main(), LetterMotions.typed)

    private val laughSample = environment.phrasing.pick("tone.laugh", Strings.card_tone_laugh_sample())
    private val shoutSample = environment.phrasing.pick("tone.shout", Strings.card_tone_shout_sample())

    private val bands = tones.mapIndexed { index, (tone, count) -> Band(index, tone, count) }

    override val settledAt = bands.last().startsAt + 1.9f
    override val hapticBeats = bands.map { HapticBeat(it.startsAt + 0.2f, 0.6f) }

    override val description =
        bands.joinToString(". ") { "${it.name}: ${labels.number(it.count)}" }

    private inner class Band(index: Int, val tone: Tone, val count: Int) {
        val startsAt = FIRST_BAND + index * BAND_INTERVAL

        private val colors = when (index) {
            0 -> palette.accent to palette.onAccent
            1 -> palette.outBubble to palette.onOutBubble
            2 -> palette.emblemEdge to palette.onEmblem
            3 -> palette.surfaceHighlight to palette.surfaceText
            else -> environment.palette.sticker.let { it.die to it.deep }
        }

        val background = colors.first
        val ink = colors.second

        val name = when (tone) {
            Tone.QUESTION -> Strings.card_tone_questions()
            Tone.LAUGH -> Strings.card_tone_laughs()
            Tone.PROFANE -> Strings.card_tone_profane()
            Tone.EDITED -> Strings.card_tone_edited()
            Tone.SHOUTING -> Strings.card_tone_shouting()
        }

        private val interval = (environment.report.volume.sent / count.toFloat()).roundToInt()

        val frequency = Strings.card_tone_frequency(labels.number(interval)).takeIf { interval > 1 }

        val numberPaint = textPaint(40f, ink, CardFonts.condensed)
        val namePaint = textPaint(17f, ink, CardFonts.regular)
        val figurePaint = textPaint(40f, ink, CardFonts.display)
            .apply { textAlign = Paint.Align.CENTER }
        val notePaint = textPaint(12f, ink, CardFonts.regular)
            .apply { textAlign = Paint.Align.RIGHT }

        fun growthAt(time: Float): Float =
            Easing.inOut(Span(startsAt, GROWTH_SECONDS).at(time))
    }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time
        val totalHeight = STAGE_HEIGHT + frame.bottomBleed - BANDS_TOP

        val growths = bands.map { it.growthAt(time) }

        val focuses = bands.mapIndexed { index, band ->
            val nextGrowth = growths.getOrNull(index + 1)
                ?: Easing.inOut(Span(band.startsAt + BAND_INTERVAL, GROWTH_SECONDS).at(time))

            growths[index] * (1 - nextGrowth)
        }

        // раскрытая полоса забирает только то, что остаётся после читаемого минимума остальных
        val minHeight = minOf(MIN_BAND_HEIGHT, totalHeight / bands.size)
        val spareHeight = totalHeight - minHeight * growths.sum()
        val totalGrowth = growths.sum().coerceAtLeast(1e-4f)
        val totalFocus = focuses.sum().coerceIn(1e-4f, 1f)
        var top = BANDS_TOP

        bands.forEachIndexed { index, band ->
            val share = growths[index] / totalGrowth * (1 - totalFocus) + focuses[index]
            val height = minHeight * growths[index] + spareHeight * share

            if (height >= 1f)
                drawBand(canvas, band, top, height, focuses[index], time, frame.sideBleed)

            top += height
        }

        title.draw(canvas, time)
    }

    private fun drawBand(
        canvas: Canvas,
        band: Band,
        top: Float,
        height: Float,
        focus: Float,
        time: Float,
        sideBleed: Float
    ) {
        val seconds = time - band.startsAt
        val spaceBelowText = (height - FOCUS_TEXT_HEIGHT).coerceAtLeast(FIGURE_HEIGHT)
        val focusScale = (spaceBelowText / FIGURE_HEIGHT).coerceAtMost(2f)

        canvas.save()
        canvas.clipRect(-sideBleed, top, STAGE_WIDTH + sideBleed, top + height + 1f)
        canvas.drawColor(band.background)

        val figureX = lerp(268f, STAGE_WIDTH / 2, focus)
        val figureY = top + lerp(height / 2, height - spaceBelowText / 2, focus)

        canvas.placed(figureX, figureY, scaleX = lerp(1f, focusScale, focus)) {
            when (band.tone) {
                Tone.QUESTION -> drawQuestions(canvas, band, seconds, time)
                Tone.LAUGH -> drawLaugh(canvas, band, seconds, time, focus)
                Tone.PROFANE -> drawSpoiler(canvas, band, time, focus)
                Tone.EDITED -> drawEdit(canvas, band, seconds)
                Tone.SHOUTING -> drawShout(canvas, band, seconds, time)
            }
        }

        val counted = Easing.outCubic(Span(band.startsAt + 0.1f, 0.9f).at(time))
        val middle = top + height / 2

        band.numberPaint.textSize = lerp(40f, 78f, focus)
        band.namePaint.textSize = lerp(17f, 23f, focus)

        canvas.drawText(
            labels.number((band.count * counted).roundToInt()),
            SIDE,
            lerp(middle - 4f, top + 78f, focus),
            band.numberPaint
        )
        canvas.drawText(band.name, SIDE, lerp(middle + 17f, top + 108f, focus), band.namePaint)

        if (band.frequency != null) {
            band.namePaint.textSize = lerp(14.5f, 19f, focus)
            band.namePaint.color = withAlpha(band.ink, 0.82f * Span(band.startsAt + 0.6f, 0.3f).at(time))
            canvas.drawText(band.frequency, SIDE, lerp(middle + 36f, top + 134f, focus), band.namePaint)
            band.namePaint.color = band.ink
        }

        canvas.restore()
    }

    private fun drawQuestions(canvas: Canvas, band: Band, seconds: Float, time: Float) {
        band.figurePaint.textSize = 74f

        for (index in 0..4) {
            val scale = springAt(seconds - 0.2f - index * 0.09f, 8f, 14f)

            if (scale <= 0f)
                continue

            band.figurePaint.color = withAlpha(band.ink, 0.35f + index * 0.16f)

            canvas.placed(
                (index - 2) * 29f,
                (index % 2) * 8f,
                (index - 2) * 8f + sin(time * 2 + index) * 4f,
                scale
            ) { canvas.drawText("?", 0f, 27f, band.figurePaint) }
        }
    }

    private fun drawLaugh(canvas: Canvas, band: Band, seconds: Float, time: Float, focus: Float) {
        val laugh = laughSample
        val step = 146f / laugh.length

        band.figurePaint.textSize = 38f
        band.figurePaint.color = band.ink

        for (index in laugh.indices.take((seconds / 0.09f).toInt().coerceAtLeast(0))) {
            val jump = abs(sin(time * 7 - index * 0.55f)) * lerp(5f, 16f, focus)

            canvas.drawText(
                laugh[index].toString(),
                (index - (laugh.length - 1) / 2f) * step,
                14f - jump,
                band.figurePaint
            )
        }
    }

    private fun drawSpoiler(canvas: Canvas, band: Band, time: Float, focus: Float) {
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
                band.ink,
                sin(age * PI.toFloat()) * 0.95f
            )
        }
    }

    private fun drawEdit(canvas: Canvas, band: Band, seconds: Float) {
        val before = Strings.card_tone_edit_before()
        val after = Strings.card_tone_edit_after()
        val fixed = ((seconds - 0.9f) / 0.2f).coerceIn(0f, 1f)
        val paint = band.namePaint
        val size = paint.textSize

        paint.textSize = 34f
        paint.color = withAlpha(band.ink, 1 - fixed)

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
                palette.accent,
                1 - fixed
            )

        paint.color = withAlpha(band.ink, fixed)
        canvas.drawText(after, -paint.measureText(after) / 2, 8f, paint)
        paint.textSize = size
        paint.color = band.ink

        band.notePaint.color = withAlpha(band.ink, fixed * 0.75f)
        canvas.drawText(Strings.card_tone_edit_mark(), 70f, 28f, band.notePaint)
    }

    private fun drawShout(canvas: Canvas, band: Band, seconds: Float, time: Float) {
        val shake = exp(-1.1f * seconds.coerceAtLeast(0f)) * 6f + 0.35f

        band.figurePaint.textSize = 48f
        band.figurePaint.color = band.ink

        canvas.drawText(
            shoutSample,
            noise(time * 60) * shake,
            17f + noise(time * 70) * shake,
            band.figurePaint
        )
    }
}