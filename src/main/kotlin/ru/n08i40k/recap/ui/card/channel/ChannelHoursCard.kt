package ru.n08i40k.recap.ui.card.channel

import android.graphics.Canvas
import android.graphics.Paint
import ru.n08i40k.recap.core.channel.PostingHours
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.CardEnvironment
import ru.n08i40k.recap.ui.card.CardFonts
import ru.n08i40k.recap.ui.card.CardFrame
import ru.n08i40k.recap.ui.card.Easing
import ru.n08i40k.recap.ui.card.HapticBeat
import ru.n08i40k.recap.ui.card.Label
import ru.n08i40k.recap.ui.card.LetterMotions
import ru.n08i40k.recap.ui.card.Slap
import ru.n08i40k.recap.ui.card.Span
import ru.n08i40k.recap.ui.card.lerp
import ru.n08i40k.recap.ui.card.placed
import ru.n08i40k.recap.ui.card.springAt
import ru.n08i40k.recap.ui.card.textPaint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal class ChannelHoursCard private constructor(
    environment: CardEnvironment,
    content: ChannelContent,
    private val hours: PostingHours
) : ChannelCard(environment, content) {
    companion object {
        private const val CENTER_X = 180f
        private const val CENTER_Y = 318f
        private const val SWEEP_START = 0.4f
        private const val SWEEP_SECONDS = 2.8f
        private const val ARC_START = 3.1f
        private const val ARC_SECONDS = 0.8f
        private const val PEAK_AT = 3.9f
        private const val ARC_RADIUS = 99f
        private const val VIEWS_RADIUS = 112f
        private const val VIEWS_LENGTH = 52f
        private const val POSTS_RADIUS = 90f
        private const val POSTS_LENGTH = 21f
        private const val POSTS_WIDTH = 9f
        private const val MIN_GAIN = 0.1

        fun create(environment: CardEnvironment, content: ChannelContent): ChannelHoursCard? =
            content.report.hours
                ?.let { ChannelHoursCard(environment, content, it) }
    }

    override val key = "channel_hours"
    override val palette = environment.palette.plain()
    override val settledAt = PEAK_AT + 2f
    override val hapticBeats =
        List(12) { HapticBeat(SWEEP_START + it * SWEEP_SECONDS / 12, 0.15f) } + HapticBeat(PEAK_AT, 1f, isBurst = true)

    private val bestHour = hours.bestHour
        ?.takeIf { it != hours.usualHour && hours.gain >= MIN_GAIN }

    private val shownHour = bestHour ?: hours.usualHour
    private val maxViews = hours.viewsByHour.maxOf { it ?: 0.0 }.coerceAtLeast(1e-6)
    private val maxPosts = hours.postsByHour.max()

    // кратчайший путь по циферблату от привычного часа к лучшему
    private val gap = Math.floorMod(shownHour - hours.usualHour + 12, 24) - 12

    private val main =
        if (bestHour != null)
            Strings.title_channel_hours_missed()
        else
            Strings.title_channel_hours_hit()

    private val title = title(Strings.title_channel_hours_lead(), main, LetterMotions.swept)

    private val hourLabels = listOf(0, 6, 12, 18)
        .map { it to Label(it.toString(), 12f, palette.text, align = Paint.Align.CENTER) }

    private val clockPaint = textPaint(43f, palette.text, CardFonts.condensed)
        .apply { textAlign = Paint.Align.CENTER }

    private val slap = Slap(PEAK_AT + 0.2f)
    private val gainText = labels.percent(hours.gain)
    private val sticker = stickerOf("+$gainText", 48f, 120f)

    private val usualNote =
        caption(Strings.card_channel_hours_usual(labels.hour(hours.usualHour)), ARC_START + 0.2f, 18f)

    private val bestNote = bestHour?.let {
        caption(Strings.card_channel_hours_best(gainText, labels.hour(it)), PEAK_AT + 0.5f, 18f)
    }

    override val description = "${Strings.title_channel_hours_lead()} $main: ${labels.hour(shownHour)}"

    private fun angleOf(hour: Float): Float =
        hour / 24f * 2 * PI.toFloat()

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time
        val sweep = Easing.inOut(Span(SWEEP_START, SWEEP_SECONDS).at(time)) * 24.6f

        for (hour in 0 until 24)
            drawHour(canvas, hour, ((sweep - hour) / 2.6f).coerceAtLeast(0f), time)

        for ((hour, label) in hourLabels)
            if (time < ARC_START || !isUnderArc(hour))
                label.draw(
                    canvas,
                    CENTER_X + sin(angleOf(hour.toFloat())) * ARC_RADIUS,
                    CENTER_Y - cos(angleOf(hour.toFloat())) * ARC_RADIUS + 4f
                )

        if (bestHour != null)
            drawArc(canvas, time)

        drawClock(canvas, time, sweep)

        if (bestHour != null)
            sticker.drawSlapped(canvas, slap, time, 84f, 128f, -7f)

        title.draw(canvas, time)
        usualNote.draw(canvas, time, SIDE, 548f)
        bestNote?.draw(canvas, time, SIDE, 584f)
    }

    private fun isUnderArc(hour: Int): Boolean {
        if (bestHour == null)
            return false

        val distance = Math.floorMod(hour - hours.usualHour + 12, 24) - 12

        return if (gap >= 0) distance in -1..gap + 1 else distance in gap - 1..1
    }

    private fun drawHour(canvas: Canvas, hour: Int, seconds: Float, time: Float) {
        val growth = springAt(seconds, 3.4f, 5f)
        val angle = angleOf(hour.toFloat())
        val views = hours.viewsByHour[hour]
        val share = ((views ?: 0.0) / maxViews).toFloat()
        val length = 3f + share * VIEWS_LENGTH * growth
        val isShown = hour == shownHour && time > ARC_START

        pen.line(
            canvas,
            CENTER_X + sin(angle) * VIEWS_RADIUS,
            CENTER_Y - cos(angle) * VIEWS_RADIUS,
            CENTER_X + sin(angle) * (VIEWS_RADIUS + length),
            CENTER_Y - cos(angle) * (VIEWS_RADIUS + length),
            if (views == null) 5f else 15f,
            if (isShown) palette.outBubble else palette.accent,
            0.3f + 0.7f * share
        )

        if (hours.postsByHour[hour] == 0)
            return

        val postsLength = 3f + POSTS_LENGTH * hours.postsByHour[hour] / maxPosts * growth
        val isUsual = hour == hours.usualHour && time > ARC_START
        val outerRadius = POSTS_RADIUS - POSTS_WIDTH / 2
        val innerRadius = outerRadius - (postsLength - POSTS_WIDTH).coerceAtLeast(0.1f)

        pen.line(
            canvas,
            CENTER_X + sin(angle) * outerRadius,
            CENTER_Y - cos(angle) * outerRadius,
            CENTER_X + sin(angle) * innerRadius,
            CENTER_Y - cos(angle) * innerRadius,
            POSTS_WIDTH * growth.coerceAtMost(1f),
            if (isUsual) palette.text else palette.secondaryText,
            if (isUsual) 1f else 0.75f
        )
    }

    private fun drawArc(canvas: Canvas, time: Float) {
        val progress = Easing.inOut(Span(ARC_START, ARC_SECONDS).at(time))

        if (progress <= 0f)
            return

        val hour = hours.usualHour + gap * progress
        val angle = angleOf(hour)

        pen.stroke.color = palette.outBubble
        pen.stroke.strokeWidth = 6f
        canvas.drawArc(
            CENTER_X - ARC_RADIUS,
            CENTER_Y - ARC_RADIUS,
            CENTER_X + ARC_RADIUS,
            CENTER_Y + ARC_RADIUS,
            hours.usualHour * 15f - 90f,
            gap * progress * 15f,
            false,
            pen.stroke
        )
        pen.circle(
            canvas,
            CENTER_X + sin(angle) * ARC_RADIUS,
            CENTER_Y - cos(angle) * ARC_RADIUS,
            8f,
            palette.outBubble
        )
    }

    private fun drawClock(canvas: Canvas, time: Float, sweep: Float) {
        val isDone = time > PEAK_AT
        val scale = if (isDone) lerp(1.35f, 1f, springAt(time - PEAK_AT, 9f, 18f)) else 1f
        val text = labels.hour(if (isDone) shownHour else sweep.toInt().coerceAtMost(23))

        clockPaint.color = if (isDone) palette.accent else palette.text

        canvas.placed(CENTER_X, CENTER_Y, scaleX = scale) {
            canvas.drawText(text, 0f, 15f, clockPaint)
        }

        val angle = angleOf(shownHour.toFloat())

        pen.shockwave(
            canvas,
            CENTER_X + sin(angle) * 140f,
            CENTER_Y - cos(angle) * 140f,
            80f,
            Span(PEAK_AT, 0.6f).at(time),
            palette.outBubble
        )
    }
}