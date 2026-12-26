package ru.n08i40k.recap.ui.card.pair

import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.roundToInt
import kotlin.math.sin
import ru.n08i40k.recap.core.report.PairReport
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
import ru.n08i40k.recap.ui.card.springAt
import ru.n08i40k.recap.ui.card.textPaint
import ru.n08i40k.recap.ui.card.withAlpha

internal class PairReplyCard private constructor(
    environment: CardEnvironment,
    pair: PairReport,
    mySeconds: Int,
    theirSeconds: Int
) : PairCard(environment, pair) {
    companion object {
        private const val MIN_SENT = 15
        private const val PLATE_WIDTH = 254f
        private const val PLATE_HEIGHT = 176f
        private const val LABEL_SIZE = 18f
        private const val MIN_LABEL_SIZE = 13f
        private const val TYPING_WIDTH = 86f
        private const val TYPING_HEIGHT = 48f

        fun create(environment: CardEnvironment, pair: PairReport): PairReplyCard? {
            val person = pair.person
            val mine = person.myReplyMedianSeconds ?: return null
            val theirs = person.peerReplyMedianSeconds ?: return null

            if (minOf(person.sent, person.received) < MIN_SENT)
                return null

            return PairReplyCard(environment, pair, mine.coerceAtLeast(1), theirs.coerceAtLeast(1))
        }
    }

    private inner class Row(
        val isMine: Boolean,
        val seconds: Int,
        val top: Float,
        startsAt: Float,
        val typingSeconds: Float
    ) {
        val typingAt = startsAt + 0.35f
        val opensAt = typingAt + typingSeconds
        val color = if (isMine) colors.mine else colors.theirs
        val avatar = Avatar(isMine, 19f)

        val value = labels.briefDuration(seconds)
        val valuePaint = fittedPaint(value, 82f, PLATE_WIDTH - 44f, colors.ink)

        val timerPaint = textPaint(38f, color, CardFonts.condensed)
            .apply { textAlign = if (isMine) Paint.Align.RIGHT else Paint.Align.LEFT }

        val label = run {
            val text = if (isMine) Strings.card_pair_reply_mine() else Strings.card_pair_reply_theirs(peerName)
            val maxWidth = PLATE_WIDTH - 44f
            val width = textPaint(LABEL_SIZE, colors.ink, CardFonts.regular).measureText(text)
            val size = (LABEL_SIZE * maxWidth / width).coerceIn(MIN_LABEL_SIZE, LABEL_SIZE)

            Label(text, size, colors.ink, CardFonts.regular, maxWidth = maxWidth + 1f)
        }
    }

    override val key = "reply"
    override val palette = environment.palette.plain()

    private val isPeerSlower = theirSeconds > mySeconds

    private val first = Row(false, theirSeconds, 98f, 0.2f, if (isPeerSlower) 2f else 0.9f)
    private val second = Row(true, mySeconds, 320f, first.opensAt + 0.5f, if (isPeerSlower) 0.9f else 2f)
    private val rows = listOf(first, second)

    override val images = rows.map { it.avatar.image }
    override val settledAt = second.opensAt + 1.8f
    override val hapticBeats = rows.map { HapticBeat(it.opensAt, 0.9f) }

    private val title =
        title(Strings.title_pair_reply_lead(), Strings.title_pair_reply_main(), LetterMotions.rushed)

    private val note = run {
        val times = (maxOf(mySeconds, theirSeconds) / minOf(mySeconds, theirSeconds).toFloat()).roundToInt()

        val text = when {
            times < 2 -> Strings.card_pair_reply_even()
            isPeerSlower -> Strings.card_pair_reply_faster_mine(times)
            else -> Strings.card_pair_reply_faster_theirs(peerName, times)
        }

        caption(text, second.opensAt + 0.5f, 18f)
    }

    override val description =
        rows.joinToString { "${if (it.isMine) Strings.pair_you() else peerName}: ${it.value}" }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        rows.forEach { drawRow(canvas, it, frame.time) }
        title.draw(canvas, frame.time)
        note.draw(canvas, frame.time, SIDE, 556f)
    }

    private fun drawRow(canvas: Canvas, row: Row, time: Float) {
        if (time < row.typingAt - 0.1f)
            return

        val opened = springAt(time - row.opensAt, 8f, 14f).coerceAtMost(1.06f)
        val width = lerp(TYPING_WIDTH, PLATE_WIDTH, opened)
        val height = lerp(TYPING_HEIGHT, PLATE_HEIGHT, opened)
        val entrance = Span(row.typingAt - 0.1f, 0.2f).at(time)
        val left = if (row.isMine) STAGE_WIDTH - 70f - width else 70f

        row.avatar.draw(
            canvas,
            if (row.isMine) STAGE_WIDTH - 42f else 42f,
            row.top + height - 20f,
            alpha = entrance
        )
        pen.box(canvas, left, row.top, width, height, 26f, row.color, entrance)

        if (time >= row.opensAt)
            drawResult(canvas, row, left, Span(0.4f, 0.4f).at(opened))
        else
            drawTyping(canvas, row, left, time)
    }

    private fun drawResult(canvas: Canvas, row: Row, left: Float, alpha: Float) {
        row.valuePaint.color = withAlpha(colors.ink, alpha)
        canvas.drawText(row.value, left + 22f, row.top + 104f, row.valuePaint)
        row.label.draw(canvas, left + 22f, row.top + 142f, alpha)
    }

    private fun drawTyping(canvas: Canvas, row: Row, left: Float, time: Float) {
        for (dot in 0 until 3)
            pen.circle(
                canvas,
                left + 27f + dot * 16f,
                row.top + 25f - sin(time * 9f - dot * 0.9f).coerceAtLeast(0f) * 8f,
                5f,
                colors.ink
            )

        val progress = Easing.outCubic(Span(row.typingAt, row.typingSeconds).at(time))
        val shown = (progress * row.seconds).toInt()

        val clock =
            if (row.seconds < 3600)
                "%d:%02d".format(shown / 60, shown % 60)
            else
                "%d:%02d:%02d".format(shown / 3600, shown / 60 % 60, shown % 60)

        val x = if (row.isMine) left - 14f else left + TYPING_WIDTH + 14f

        canvas.drawText(clock, x, row.top + 37f, row.timerPaint)
    }
}