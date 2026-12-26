package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.graphics.Paint
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.i18n.Strings
import java.time.temporal.ChronoUnit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

internal class SummaryCard private constructor(environment: CardEnvironment) : RecapCard(environment) {
    companion object {
        private const val CENTER_Y = 278f
        private const val INNER_RADIUS = 84f
        private const val MONTH_RADIUS = 65f
        private const val RAY_LENGTH = 84f
        private const val SWEEP_START = 0.4f
        private const val SWEEP_SECONDS = 3f
        private const val MAX_DAYS = 366
        private const val MIN_DAYS = 28

        fun create(environment: CardEnvironment): SummaryCard? {
            val days = daysOf(environment.report.period)

            return if (days in MIN_DAYS..MAX_DAYS)
                SummaryCard(environment)
            else
                null
        }

        private fun daysOf(period: RecapPeriod): Int =
            ChronoUnit.DAYS.between(period.start, period.endExclusive).toInt()
    }

    override val key = "summary"
    override val palette = environment.palette.plain()

    private val labels = environment.labels
    private val report = environment.report
    private val start = report.period.start
    private val days = daysOf(report.period)
    private val elapsed = report.completeness.elapsedDays
    private val isYear = report.period == RecapPeriod.ofYear(start.year)
    private val statsAt = SWEEP_START + SWEEP_SECONDS + 0.3f

    override val settledAt = statsAt + 1.8f
    override val hapticBeats =
        (0 until 12).map { HapticBeat(SWEEP_START + SWEEP_SECONDS * (it + 0.5f) / 12, 0.12f) } +
                HapticBeat(statsAt, 0.9f)

    private val counts = List(elapsed) { report.rhythm.sentByDay[start.plusDays(it.toLong())] ?: 0 }
    private val loudest = counts.max().coerceAtLeast(1)
    private val loudestDay = counts.indexOf(loudest)
    private val loudestMonth = start.plusDays(loudestDay.toLong()).monthValue - 1

    private val avatar = PeerImage(environment, chatId = null, 82f)
    override val images = listOf(avatar)

    private val title = title(Strings.title_summary_lead(), labels.periodName, LetterMotions.risen)

    private val months = List(12) {
        Label(
            labels.brieflyMonth(it),
            11.5f,
            if (it == loudestMonth) palette.accent else palette.text,
            align = Paint.Align.CENTER
        )
    }

    private val record = report.volume.recordDay?.let {
        Label(
            Strings.card_summary_record(labels.number(it.count), labels.dayAndMonth(it.day)),
            18f,
            palette.accent,
            align = Paint.Align.CENTER
        )
    }

    private val stats = listOfNotNull(
        stat(report.volume.sent, Strings.card_summary_sent(), statsAt, 40f),

        report.people.top
            .firstOrNull { !it.isNameHidden && environment.peers.nameOf(it.chatId).isNotEmpty() }
            ?.let { textStat(environment.peers.shortNameOf(it.chatId), Strings.card_summary_person(), 1) },

        report.rhythm.peak?.let { textStat(labels.hour(it.hour), Strings.card_summary_peak(), 2) },

        report.text.favoriteWords.firstOrNull()
            ?.let { textStat(it.term, Strings.card_summary_word(labels.number(it.count)), 3) }
    )

    override val description =
        "${labels.periodName}: ${Strings.card_summary_sent()} ${labels.number(report.volume.sent)}"

    private fun textStat(value: String, label: String, index: Int) =
        StatFigure(
            { value },
            label,
            40f,
            palette.accent,
            palette.text,
            statsAt + index * 0.15f
        )

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time
        val run = Easing.inOut(Span(SWEEP_START, SWEEP_SECONDS).at(time)) * elapsed

        title.draw(canvas, time)

        counts.forEachIndexed { day, count ->
            if (day <= run)
                drawRay(canvas, day, count, run - day, time)
        }

        if (isYear)
            months.forEachIndexed { month, label ->
                val angle = (month + 0.5f) / 12 * 2 * PI.toFloat()

                label.draw(
                    canvas,
                    180f + sin(angle) * MONTH_RADIUS,
                    CENTER_Y - cos(angle) * MONTH_RADIUS + 4.5f,
                    Span(0.4f + month * 0.2f, 0.3f).at(time)
                )
            }

        avatar.draw(canvas, 180f, CENTER_Y, springAt(time - 0.1f, 7f, 11f), frame.tilt * 5f)
        record?.draw(
            canvas,
            180f,
            CENTER_Y + INNER_RADIUS + RAY_LENGTH + 26f,
            Span(statsAt - 0.1f, 0.4f).at(time)
        )

        stats.forEachIndexed { index, stat ->
            stat.draw(canvas, time, SIDE + index % 2 * 168f, 526f + index / 2 * 74f)
        }
    }

    private fun drawRay(canvas: Canvas, day: Int, count: Int, age: Float, time: Float) {
        val angle = day / days.toFloat() * 2 * PI.toFloat()
        val isLoudest = day == loudestDay
        val growth = springAt(age / 14f + 0.01f, 3f, 5f)
        val length = 3f + RAY_LENGTH * sqrt(count / loudest.toFloat()) * growth
        val month = start.plusDays(day.toLong()).monthValue - 1
        val pulse = if (isLoudest && time > statsAt) 1 + 0.04f * sin(time * 4) else 1f

        val color = when {
            isLoudest -> palette.outBubble
            isYear && month == loudestMonth -> palette.accent
            else -> palette.text
        }

        pen.line(
            canvas,
            180f + sin(angle) * INNER_RADIUS,
            CENTER_Y - cos(angle) * INNER_RADIUS,
            180f + sin(angle) * (INNER_RADIUS + length * pulse),
            CENTER_Y - cos(angle) * (INNER_RADIUS + length * pulse),
            if (isLoudest) 4.5f else 1.9f,
            color
        )
    }
}