package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.graphics.Paint
import android.text.Layout
import ru.n08i40k.recap.core.report.DayPart
import ru.n08i40k.recap.i18n.Strings
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

internal class RhythmCard private constructor(
    environment: CardEnvironment,
    private val peakDay: Int,
    private val peakHour: Int
) : RecapCard(environment) {
    companion object {
        private const val CENTER_X = STAGE_WIDTH / 2
        private const val CENTER_Y = 326f
        private const val INNER_RADIUS = 66f
        private const val RING_STEP = 12.8f
        private const val RING_WIDTH = 11f

        private const val GAP_DEGREES = 23f
        private const val HOUR_DEGREES = (360f - GAP_DEGREES) / 24
        private const val CELL_GAP = 1.4f

        private const val SWEEP_START = 0.4f
        private const val SWEEP_SECONDS = 3f
        private const val PEAK_AT = SWEEP_START + SWEEP_SECONDS

        private const val MIN_MESSAGES = 50

        fun create(environment: CardEnvironment): RhythmCard? {
            val rhythm = environment.report.rhythm

            if (rhythm.heatmap.sumOf { it.sum() } < MIN_MESSAGES)
                return null

            return rhythm.peak
                ?.let { RhythmCard(environment, it.weekday, it.hour) }
        }
    }

    override val key = "rhythm"
    override val palette = environment.palette.plain()

    override val settledAt = PEAK_AT + 1.4f
    override val hapticBeats =
        (0 until 24 step 3).map { HapticBeat(SWEEP_START + SWEEP_SECONDS * it / 24f, 0.1f) } +
                HapticBeat(PEAK_AT, 1f)

    private val labels = environment.labels
    private val heatmap = environment.report.rhythm.heatmap
    private val maxCount = heatmap.maxOf { it.max() }.coerceAtLeast(1)

    private val title =
        title(Strings.title_rhythm_lead(), Strings.title_rhythm_main(), LetterMotions.swept)

    private val dayLabels = List(7) {
        Label(
            labels.weekday(it).lowercase(),
            12f,
            if (it == peakDay) palette.accent else palette.text,
            align = Paint.Align.CENTER
        )
    }

    private val hourLabels = listOf("6", "12", "18")
        .map { Label(it, 18f, palette.text, align = Paint.Align.CENTER) }

    private val clockPaint = textPaint(43f, palette.text, CardFonts.condensed)
        .apply { textAlign = Paint.Align.CENTER }

    private val peakName =
        Label(labels.fullWeekday(peakDay), 16f, palette.text, align = Paint.Align.CENTER, maxWidth = 106f)

    private val note = run {
        val rhythm = environment.report.rhythm
        val weekend = rhythm.heatmap.takeLast(2).sumOf { it.sum() }
        val total = rhythm.heatmap.sumOf { it.sum() }

        val phrases = listOf(
            Strings.card_rhythm_night(labels.percent(rhythm.shareByDayPart.getValue(DayPart.NIGHT))),
            Strings.card_rhythm_weekend(labels.percent(weekend / total.toDouble())),
            Strings.card_rhythm_morning(labels.percent(rhythm.shareByDayPart.getValue(DayPart.MORNING)))
        )

        caption(environment.phrasing.pick("rhythm.note", phrases), PEAK_AT + 0.4f, 18f, alignment = Layout.Alignment.ALIGN_CENTER)
    }

    override val description =
        "${Strings.title_rhythm_lead()} ${Strings.title_rhythm_main()}: " +
                "${labels.fullWeekday(peakDay)}, ${labels.hour(peakHour)}"

    private val arcs = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time
        val sweep = Easing.inOut(Span(SWEEP_START, SWEEP_SECONDS).at(time))

        title.draw(canvas, time)

        for (day in 0 until 7) {
            val radius = INNER_RADIUS + day * RING_STEP

            for (hour in 0 until 24)
                drawCell(canvas, day, hour, radius, sweep)

            dayLabels[day].draw(canvas, CENTER_X, CENTER_Y - radius + 4.5f, Span(0.3f, 0.4f).at(time))
        }

        val outside = INNER_RADIUS + 7 * RING_STEP + 6f

        hourLabels[0].draw(canvas, CENTER_X + outside, CENTER_Y + 6f)
        hourLabels[1].draw(canvas, CENTER_X, CENTER_Y + outside + 14f)
        hourLabels[2].draw(canvas, CENTER_X - outside, CENTER_Y + 6f)

        if (time >= PEAK_AT)
            drawPeak(canvas, time - PEAK_AT)

        drawClock(canvas, time, sweep)
        note.draw(canvas, time, SIDE, 590f)
    }

    private fun drawCell(canvas: Canvas, day: Int, hour: Int, radius: Float, sweep: Float) {
        val moment = (hour + day * 0.25f) / 25f

        if (moment > sweep)
            return

        val intensity = sqrt(heatmap[day][hour] / maxCount.toFloat())
        val pop = springAt((sweep - moment) * 22f + 0.02f, 3f, 5f)

        arcs.strokeWidth = RING_WIDTH * pop.coerceAtMost(1.15f)
        arcs.color = withAlpha(palette.accent, 0.08f + 0.92f * intensity * intensity)
        drawArc(canvas, hour, radius)
    }

    private fun drawArc(canvas: Canvas, hour: Int, radius: Float) =
        canvas.drawArc(
            CENTER_X - radius,
            CENTER_Y - radius,
            CENTER_X + radius,
            CENTER_Y + radius,
            startOf(hour),
            HOUR_DEGREES - CELL_GAP,
            false,
            arcs
        )

    private fun startOf(hour: Int): Float =
        -90f + GAP_DEGREES / 2 + hour * HOUR_DEGREES + CELL_GAP / 2

    private fun drawPeak(canvas: Canvas, seconds: Float) {
        val radius = INNER_RADIUS + peakDay * RING_STEP
        val pop = springAt(seconds + 0.02f, 7f, 13f)

        arcs.strokeCap = Paint.Cap.ROUND
        arcs.strokeWidth = RING_WIDTH + 7f * pop
        arcs.color = palette.text
        drawArc(canvas, peakHour, radius)

        arcs.strokeWidth = RING_WIDTH + 1f * pop
        arcs.color = palette.outBubble
        drawArc(canvas, peakHour, radius)
        arcs.strokeCap = Paint.Cap.BUTT

        val angle = Math.toRadians((startOf(peakHour) + HOUR_DEGREES / 2).toDouble())

        pen.shockwave(
            canvas,
            CENTER_X + cos(angle).toFloat() * radius,
            CENTER_Y + sin(angle).toFloat() * radius,
            60f,
            seconds / 0.7f,
            palette.text
        )
    }

    private fun drawClock(canvas: Canvas, time: Float, sweep: Float) {
        val isSettled = time >= PEAK_AT
        val hour = if (isSettled) peakHour else (sweep * 24).toInt().coerceAtMost(23)
        val scale = if (isSettled) lerp(1.35f, 1f, springAt(time - PEAK_AT, 9f, 18f)) else 1f

        canvas.placed(CENTER_X, CENTER_Y, scaleX = scale) {
            clockPaint.color = if (isSettled) palette.accent else palette.text
            canvas.drawText(labels.hour(hour), 0f, if (isSettled) 24f else 15f, clockPaint)

            if (isSettled)
                peakName.draw(canvas, 0f, -20f)
        }
    }
}