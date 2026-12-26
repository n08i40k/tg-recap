package ru.n08i40k.recap.ui.card.pair

import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import ru.n08i40k.recap.core.report.PairReport
import ru.n08i40k.recap.core.report.RecapReport
import ru.n08i40k.recap.core.report.SharedHours
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.CardEnvironment
import ru.n08i40k.recap.ui.card.CardFonts
import ru.n08i40k.recap.ui.card.CardFrame
import ru.n08i40k.recap.ui.card.Easing
import ru.n08i40k.recap.ui.card.HapticBeat
import ru.n08i40k.recap.ui.card.Label
import ru.n08i40k.recap.ui.card.LetterMotions
import ru.n08i40k.recap.ui.card.Span
import ru.n08i40k.recap.ui.card.lerp
import ru.n08i40k.recap.ui.card.placed
import ru.n08i40k.recap.ui.card.springAt
import ru.n08i40k.recap.ui.card.textPaint

internal class PairHoursCard private constructor(
    environment: CardEnvironment,
    pair: PairReport,
    private val shared: SharedHours
) : PairCard(environment, pair) {
    companion object {
        private const val CENTER_X = STAGE_WIDTH / 2
        private const val CENTER_Y = 334f
        private const val RADIUS = 112f
        private const val RAY_GAP = 18f
        private const val MAX_OUTSIDE = 40f
        private const val MAX_INSIDE = 30f

        private const val SWEEP_START = 0.4f
        private const val SWEEP_SECONDS = 3f
        private const val FINALE = 3.5f

        private const val MIN_MESSAGES = 50

        fun create(environment: CardEnvironment, pair: PairReport): PairHoursCard? =
            pair.sharedHours
                ?.takeIf { pair.total >= MIN_MESSAGES }
                ?.let { PairHoursCard(environment, pair, it) }
    }

    override val key = "hours"
    override val palette = environment.palette.plain()

    override val settledAt = FINALE + 1.6f
    override val hapticBeats =
        (0 until 24 step 3).map { HapticBeat(SWEEP_START + SWEEP_SECONDS * it / 24f, 0.1f) } +
                HapticBeat(FINALE, 1f)

    private val mine = sharesOf(pair.mine)
    private val theirs = sharesOf(pair.theirs)

    private val title =
        title(Strings.title_pair_hours_lead(), Strings.title_pair_hours_main(), LetterMotions.swept)

    private val hourLabels = listOf(0, 6, 12, 18)
        .associateWith { Label(it.toString(), 15f, palette.text, align = Paint.Align.CENTER) }

    private val range =
        if (shared.length == 1)
            labels.hour(shared.start)
        else
            "${shared.start}–${shared.end}"

    private val clockPaint = textPaint(36f, palette.text, CardFonts.condensed)
        .apply { textAlign = Paint.Align.CENTER }
    private val rangePaint = fittedPaint(range, 38f, 92f, palette.accent, Paint.Align.CENTER)

    private val together =
        Label(Strings.card_pair_hours_together(), 16f, palette.text, CardFonts.regular, Paint.Align.CENTER, 110f)

    private val note = caption(
        Strings.card_pair_hours_share(labels.percent(shared.share)),
        FINALE + 0.4f,
        18f
    )

    override val description = "${Strings.card_pair_hours_together()}: $range"

    private fun sharesOf(report: RecapReport): List<Float> {
        val hours = report.rhythm.sentByHour
        val max = hours.max().coerceAtLeast(1)

        return hours.map { it / max.toFloat() }
    }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time
        val sweep = Easing.inOut(Span(SWEEP_START, SWEEP_SECONDS).at(time)) * 24.6f

        for (hour in 0 until 24)
            drawHour(canvas, hour, sweep, isSettled = time > FINALE)

        drawClock(canvas, time, sweep)
        title.draw(canvas, time)
        drawLegend(canvas, 566f, Span(0.3f, 0.3f).at(time))
        note.draw(canvas, time, SIDE, 606f)
    }

    private fun drawHour(canvas: Canvas, hour: Int, sweep: Float, isSettled: Boolean) {
        val angle = hour / 24f * 2 * PI.toFloat()
        val dx = sin(angle)
        val dy = -cos(angle)
        val growth = springAt((sweep - hour) / 2.6f, 3.4f, 5f)

        val fading = if (isSettled && hour !in shared) 0.42f else 1f
        val alpha = fading * (0.35f + 0.65f * growth.coerceIn(0f, 1f))
        val outside = 3f + MAX_OUTSIDE * mine[hour] * growth
        val inside = 3f + MAX_INSIDE * theirs[hour] * growth

        fun ray(from: Float, to: Float, width: Float, color: Int) =
            pen.line(
                canvas,
                CENTER_X + dx * from,
                CENTER_Y + dy * from,
                CENTER_X + dx * to,
                CENTER_Y + dy * to,
                width,
                color,
                alpha
            )

        ray(RADIUS + RAY_GAP, RADIUS + RAY_GAP + outside, 13f, colors.mine)
        ray(RADIUS - RAY_GAP, RADIUS - RAY_GAP - inside, 9f, colors.theirs)

        val label = hourLabels[hour]
        val x = CENTER_X + dx * RADIUS
        val y = CENTER_Y + dy * RADIUS

        if (label != null)
            label.draw(canvas, x, y + 5f)
        else
            pen.circle(canvas, x, y, 1.5f, palette.secondaryText)
    }

    private fun drawClock(canvas: Canvas, time: Float, sweep: Float) {
        if (time < FINALE) {
            canvas.drawText(labels.hour(sweep.toInt().coerceAtMost(23)), CENTER_X, CENTER_Y + 13f, clockPaint)
            return
        }

        canvas.placed(CENTER_X, CENTER_Y, scaleX = lerp(1.35f, 1f, springAt(time - FINALE + 1e-4f, 9f, 18f))) {
            together.draw(canvas, 0f, -16f)
            canvas.drawText(range, 0f, 22f, rangePaint)
        }
        pen.shockwave(canvas, CENTER_X, CENTER_Y, 180f, Span(FINALE, 0.65f).at(time), palette.text)
    }
}
