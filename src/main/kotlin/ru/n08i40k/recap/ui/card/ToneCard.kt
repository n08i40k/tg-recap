package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.graphics.Paint
import ru.n08i40k.recap.i18n.Strings
import kotlin.math.roundToInt

internal class ToneCard private constructor(
    environment: CardEnvironment,
    tones: List<Pair<Tone, Int>>
) : RecapCard(environment) {
    companion object {
        private const val MIN_BANDS = 3
        private const val MIN_COUNT = 5

        private const val BANDS_TOP = 92f
        private const val FIRST_BAND = 0.35f
        private const val BAND_INTERVAL = 1.25f
        private const val MIN_BAND_HEIGHT = 86f
        private const val FOCUS_TEXT_HEIGHT = 150f

        fun create(environment: CardEnvironment): ToneCard? {
            val text = environment.report.text

            return Tone.entries
                .map { it to it.countIn(text) }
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

    private val bands = tones.mapIndexed { index, (tone, count) -> Band(index, tone, count) }

    private val layout = BandLayout(bands.map { it.startsAt }, BAND_INTERVAL, MIN_BAND_HEIGHT)

    override val settledAt = bands.last().startsAt + 1.9f
    override val hapticBeats = bands.map { HapticBeat(it.startsAt + 0.2f, 0.6f) }

    override val description =
        bands.joinToString(". ") { "${it.name}: ${labels.number(it.count)}" }

    private inner class Band(index: Int, tone: Tone, val count: Int) {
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

        val name = tone.label

        private val interval = (environment.report.volume.sent / count.toFloat()).roundToInt()

        val frequency = Strings.card_tone_frequency(labels.number(interval)).takeIf { interval > 1 }

        val numberPaint = textPaint(40f, ink, CardFonts.condensed)
        val namePaint = textPaint(17f, ink, CardFonts.regular)
        val figure = ToneFigure(tone, ink, palette.accent, environment.phrasing, pen)
    }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time
        val totalHeight = STAGE_HEIGHT + frame.bottomBleed - BANDS_TOP

        layout.slotsAt(time, BANDS_TOP, totalHeight).forEachIndexed { index, slot ->
            if (slot.height >= 1f)
                drawBand(canvas, bands[index], slot.top, slot.height, slot.focus, time, frame.sideBleed)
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
        val spaceBelowText = (height - FOCUS_TEXT_HEIGHT).coerceAtLeast(ToneFigure.HEIGHT)
        val focusScale = (spaceBelowText / ToneFigure.HEIGHT).coerceAtMost(2f)

        canvas.save()
        canvas.clipRect(-sideBleed, top, STAGE_WIDTH + sideBleed, top + height + 1f)
        canvas.drawColor(band.background)

        val figureX = lerp(268f, STAGE_WIDTH / 2, focus)
        val figureY = top + lerp(height / 2, height - spaceBelowText / 2, focus)

        canvas.placed(figureX, figureY, scaleX = lerp(1f, focusScale, focus)) {
            band.figure.draw(canvas, seconds, time, focus)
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
}
