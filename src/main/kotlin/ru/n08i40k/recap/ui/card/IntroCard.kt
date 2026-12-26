package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.i18n.Strings
import kotlin.math.abs
import kotlin.math.sin

internal class IntroCard(environment: CardEnvironment) : RecapCard(environment) {
    companion object {
        const val HINT_AT = 1.9f

        private const val YEAR_Y = 268f
    }

    override val key = "intro"
    override val palette = environment.palette.plain()

    private val labels = environment.labels
    private val colors = environment.palette.sticker
    private val period = environment.report.period
    private val isYear = period == RecapPeriod.ofYear(period.start.year)

    private val periodSlap = Slap(0.25f)
    private val nameSlap = Slap(0.85f)

    override val settledAt = 3f
    override val hapticBeats =
        listOf(HapticBeat(periodSlap.landsAt, 1f, isBurst = true), HapticBeat(nameSlap.landsAt, 0.7f))

    private val lines =
        if (isYear)
            period.start.year.toString().chunked(2)
        else
            labels.periodName.split(' ')

    private val periodSticker = Sticker(
        lines,
        minOf(212f, 286f / lines.maxOf { textPaint(100f, 0, CardFonts.display).measureText(it) } * 100f),
        colors.vivid,
        colors.die
    )

    private val nameSticker = Sticker(listOf(Strings.card_intro_name()), 50f, colors.deep, colors.die)

    private val dates = caption(
        Strings.card_intro_dates(
            labels.dayAndMonth(period.start),
            labels.dayAndMonth(period.start.plusDays(environment.report.completeness.elapsedDays - 1L))
        ),
        1.3f,
        17f
    )

    private val hint = caption(Strings.card_intro_hint(), HINT_AT, 18f)

    override val description = "${Strings.card_intro_name()}, ${labels.periodName}"

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time
        val breath = sin(time * 1.4f) * 0.8f

        pen.shockwave(canvas, 180f, YEAR_Y, 330f, Span(periodSlap.landsAt, 0.8f).at(time), palette.accent)

        if (periodSlap.isVisible(time))
            periodSticker.draw(
                canvas,
                180f,
                YEAR_Y,
                -7f + breath + frame.tilt * 3f,
                periodSlap.scaleAt(time),
                periodSlap.liftAt(time)
            )

        if (nameSlap.isVisible(time))
            nameSticker.draw(
                canvas,
                232f,
                YEAR_Y + periodSticker.height / 2 + 54f,
                6f - breath + frame.tilt * 5f,
                nameSlap.scaleAt(time),
                nameSlap.liftAt(time)
            )

        dates.draw(canvas, time, SIDE, 556f)
        hint.draw(canvas, time, SIDE, 604f)
        drawArrow(canvas, time)
    }

    private fun drawArrow(canvas: Canvas, time: Float) {
        val alpha = Span(HINT_AT + 0.4f, 0.4f).at(time)
        val push = abs(sin(time * 3)) * 9f

        canvas.placed(224f + push, 598f) {
            pen.line(canvas, 0f, 0f, 40f, 0f, 3.4f, palette.accent, alpha)
            pen.line(canvas, 40f, 0f, 29f, -10f, 3.4f, palette.accent, alpha)
            pen.line(canvas, 40f, 0f, 29f, 10f, 3.4f, palette.accent, alpha)
        }
    }
}
