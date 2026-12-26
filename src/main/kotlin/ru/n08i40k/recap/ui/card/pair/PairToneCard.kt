package ru.n08i40k.recap.ui.card.pair

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import ru.n08i40k.recap.core.report.PairReport
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.BandLayout
import ru.n08i40k.recap.ui.card.CardEnvironment
import ru.n08i40k.recap.ui.card.CardFonts
import ru.n08i40k.recap.ui.card.CardFrame
import ru.n08i40k.recap.ui.card.Easing
import ru.n08i40k.recap.ui.card.HapticBeat
import ru.n08i40k.recap.ui.card.LetterMotions
import ru.n08i40k.recap.ui.card.Span
import ru.n08i40k.recap.ui.card.Tone
import ru.n08i40k.recap.ui.card.ToneFigure
import ru.n08i40k.recap.ui.card.lerp
import ru.n08i40k.recap.ui.card.placed
import ru.n08i40k.recap.ui.card.springAt
import ru.n08i40k.recap.ui.card.textPaint
import ru.n08i40k.recap.ui.card.withAlpha

internal class PairToneCard private constructor(
    environment: CardEnvironment,
    pair: PairReport,
    tones: List<Tone>
) : PairCard(environment, pair) {
    companion object {
        private const val MIN_BANDS = 3
        private const val MIN_COUNT = 5

        private const val BANDS_TOP = 88f
        private const val FIRST_BAND = 0.3f
        private const val BAND_INTERVAL = 1.35f
        private const val MIN_BAND_HEIGHT = 92f
        private const val GAP = 3f
        private const val STEP = 6f

        private const val FOCUS_HEADER = 96f
        private const val FOCUS_FOOTER = 110f

        fun create(environment: CardEnvironment, pair: PairReport): PairToneCard? =
            Tone.entries
                .associateWith { it.countIn(pair.mine.text) + it.countIn(pair.theirs.text) }
                .filterValues { it >= MIN_COUNT }
                .entries
                .sortedByDescending { it.value }
                .map { it.key }
                .takeIf { it.size >= MIN_BANDS }
                ?.let { PairToneCard(environment, pair, it) }
    }

    private inner class Band(index: Int, tone: Tone) {
        val startsAt = FIRST_BAND + index * BAND_INTERVAL
        val mine = tone.countIn(pair.mine.text)
        val theirs = tone.countIn(pair.theirs.text)
        val myShare = mine / (mine + theirs).toFloat()

        val name = tone.label
        val figure = ToneFigure(tone, colors.ink, colors.ink, environment.phrasing, pen)

        val namePaint = textPaint(17f, colors.ink, CardFonts.regular)
        val focusedName = fittedPaint(name, 36f, 196f, colors.ink, Paint.Align.CENTER)

        val myPaint = textPaint(40f, colors.ink, CardFonts.condensed)
        val theirPaint = textPaint(40f, colors.ink, CardFonts.condensed)
            .apply { textAlign = Paint.Align.RIGHT }
    }

    override val key = "tone"
    override val palette = environment.palette.plain()

    private val bands = tones.mapIndexed(::Band)
    private val layout = BandLayout(bands.map { it.startsAt }, BAND_INTERVAL, MIN_BAND_HEIGHT)

    override val settledAt = bands.last().startsAt + 2.1f
    override val hapticBeats = bands.map { HapticBeat(it.startsAt + 0.35f, 0.7f) }

    private val me = Avatar(isMine = true, 22f)
    private val peer = Avatar(isMine = false, 22f)

    override val images = listOf(me.image, peer.image)

    private val title =
        title(Strings.title_pair_tone_lead(), Strings.title_pair_tone_main(), LetterMotions.typed)

    override val description = bands.joinToString(". ") {
        "${it.name}: ${Strings.pair_you()} ${labels.number(it.mine)}, $peerName ${labels.number(it.theirs)}"
    }

    private val area = Path()

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val height = STAGE_HEIGHT + frame.bottomBleed - BANDS_TOP

        layout.slotsAt(frame.time, BANDS_TOP, height).forEachIndexed { index, slot ->
            if (slot.height >= 1f)
                drawBand(canvas, index, slot, frame)
        }

        title.draw(canvas, frame.time)
    }

    private fun drawBand(canvas: Canvas, index: Int, slot: BandLayout.Slot, frame: CardFrame) {
        val band = bands[index]
        val time = frame.time
        val seconds = time - band.startsAt

        // высокой полоса бывает только раскрытой, в низкой крупные подписи налезли бы друг на друга
        val focus = slot.focus * Span(230f, 170f).at(slot.height)

        canvas.save()
        canvas.clipRect(-frame.sideBleed, slot.top, STAGE_WIDTH + frame.sideBleed, slot.top + slot.height + 1f)
        canvas.drawColor(colors.theirs)
        drawMySide(canvas, band, slot, focus, seconds, time, frame.sideBleed)

        val free = slot.height - FOCUS_HEADER - FOCUS_FOOTER
        val focusScale = (free / ToneFigure.HEIGHT).coerceIn(0.8f, 2.1f)

        canvas.placed(
            STAGE_WIDTH / 2,
            slot.top + lerp(slot.height / 2 - 10f, FOCUS_HEADER + free / 2, focus),
            scaleX = lerp(0.72f, focusScale, focus)
        ) { band.figure.draw(canvas, seconds, time, focus) }

        drawNumbers(canvas, band, slot, focus, seconds)

        me.draw(canvas, 46f, slot.top + 48f, alpha = focus)
        peer.draw(canvas, STAGE_WIDTH - 46f, slot.top + 48f, alpha = focus)

        if (index > 0)
            pen.box(
                canvas,
                -frame.sideBleed,
                slot.top,
                STAGE_WIDTH + frame.sideBleed * 2,
                GAP,
                0f,
                palette.gradient.first()
            )

        canvas.restore()
    }

    private fun settledAt(seconds: Float): Float =
        springAt(seconds - 0.35f, 4f, 11f)

    private fun drawMySide(
        canvas: Canvas,
        band: Band,
        slot: BandLayout.Slot,
        focus: Float,
        seconds: Float,
        time: Float,
        sideBleed: Float
    ) {
        val share = lerp(0.5f, band.myShare, settledAt(seconds)).coerceIn(0.04f, 0.96f)
        val wave = 8f * focus * exp(-(seconds - 0.5f).coerceAtLeast(0f))
        val bottom = slot.height + STEP
        var y = 0f

        area.rewind()
        area.moveTo(-sideBleed, slot.top)

        while (y <= bottom) {
            area.lineTo(STAGE_WIDTH * share + sin(y * 0.06f + time * 9f) * wave, slot.top + y)
            y += STEP
        }

        area.lineTo(-sideBleed, slot.top + bottom)
        area.close()
        pen.shape(canvas, area, colors.mine)
    }

    private fun drawNumbers(canvas: Canvas, band: Band, slot: BandLayout.Slot, focus: Float, seconds: Float) {
        val counted = Easing.outCubic(((seconds - 0.2f) / 0.9f).coerceIn(0f, 1f))
        val baseline = slot.top + lerp(slot.height / 2 + 14f, slot.height - 40f, focus)
        val isMineMore = band.mine >= band.theirs

        fun drawNumber(value: Int, paint: Paint, x: Float, isMore: Boolean) {
            paint.textSize = lerp(if (isMore) 44f else 30f, if (isMore) 92f else 58f, focus)
            paint.color = withAlpha(colors.ink, if (isMore) 1f else 0.8f)

            val text = labels.number((value * counted).roundToInt())
            val width = paint.measureText(labels.number(value))
            val available = lerp(92f, 180f, focus)

            if (width > available)
                paint.textSize *= available / width

            canvas.drawText(text, x, baseline, paint)
        }

        drawNumber(band.mine, band.myPaint, SIDE, isMineMore)
        drawNumber(band.theirs, band.theirPaint, STAGE_WIDTH - SIDE, !isMineMore)

        band.focusedName.color = withAlpha(colors.ink, focus)
        canvas.drawText(band.name, STAGE_WIDTH / 2, slot.top + 60f, band.focusedName)

        band.namePaint.color = withAlpha(colors.ink, 1 - focus * 2)
        band.namePaint.textAlign = Paint.Align.CENTER
        canvas.drawText(band.name, STAGE_WIDTH / 2, slot.top + slot.height / 2 + 34f, band.namePaint)
    }
}
