package ru.n08i40k.recap.ui.card.pair

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.exp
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
import ru.n08i40k.recap.ui.card.Slap
import ru.n08i40k.recap.ui.card.Span
import ru.n08i40k.recap.ui.card.Sticker
import ru.n08i40k.recap.ui.card.WHITE
import ru.n08i40k.recap.ui.card.lerp
import ru.n08i40k.recap.ui.card.placed
import ru.n08i40k.recap.ui.card.textPaint
import ru.n08i40k.recap.ui.card.withAlpha

internal class PairSummaryCard(environment: CardEnvironment, pair: PairReport) : PairCard(environment, pair) {
    private companion object {
        const val SLAP_AT = 2f
        const val CUT_RIGHT = 240f
        const val CUT_LEFT = 370f
    }

    override val key = "summary"
    override val palette = environment.palette.plate(colors.mine, colors.ink)

    private val slap = Slap(SLAP_AT)

    override val settledAt = slap.landsAt + 1.4f
    override val hapticBeats = listOf(HapticBeat(0.6f, 0.4f), HapticBeat(slap.landsAt, 1f, isBurst = true))

    private val me = Avatar(isMine = true, 42f)
    private val peer = Avatar(isMine = false, 42f)

    override val images = listOf(me.image, peer.image)

    private inner class Fact(
        private val value: Int,
        label: String,
        size: Float,
        maxWidth: Float,
        align: Paint.Align,
        private val x: Float,
        private val baseline: Float,
        private val format: (Int) -> String
    ) {
        private val paint = fittedPaint(format(value), size, maxWidth, colors.ink, align)
        private val label = Label(label, 17f, colors.ink, CardFonts.regular, align, maxWidth)

        fun draw(canvas: Canvas, seconds: Float) {
            if (seconds <= 0f)
                return

            val alpha = seconds / 0.3f
            val counted = Easing.outCubic(seconds.coerceAtMost(1f))

            paint.color = withAlpha(colors.ink, alpha)
            canvas.drawText(format((value * counted).roundToInt()), x, baseline, paint)
            label.draw(canvas, x, baseline + 24f, alpha)
        }
    }

    private val replies = pair.person.myReplyMedianSeconds to pair.person.peerReplyMedianSeconds

    private val myFacts = listOfNotNull(
        factOf(pair.mine.volume.sent, Strings.card_pair_summary_sent(pair.mine.volume.sent), 66f, 206f, false, 130f, 66f),
        replies.first?.let {
            factOf(it, Strings.card_pair_summary_reply_mine(), 48f, 164f, false, SIDE, 176f, labels::briefDuration)
        },
        factOf(
            pair.person.startedByMe,
            Strings.card_pair_summary_starts_mine(pair.person.startedByMe),
            48f,
            130f,
            false,
            206f,
            176f
        )
    )

    private val theirFacts = run {
        val starts = pair.person.conversations - pair.person.startedByMe

        listOfNotNull(
            factOf(
                pair.theirs.volume.sent,
                Strings.card_pair_summary_sent(pair.theirs.volume.sent),
                66f,
                206f,
                true,
                230f,
                582f
            ),
            replies.second?.let {
                factOf(
                    it,
                    Strings.card_pair_summary_reply_theirs(),
                    48f,
                    164f,
                    true,
                    STAGE_WIDTH - SIDE,
                    464f,
                    labels::briefDuration
                )
            },
            factOf(starts, Strings.card_pair_summary_starts_theirs(starts), 48f, 130f, true, 156f, 464f)
        )
    }

    private val sticker = run {
        val streak = pair.streak?.takeIf { it.days > 1 }

        val lines =
            if (streak != null)
                Strings.card_pair_summary_streak(streak.days).split('|')
            else
                listOf(labels.number(pair.total), Strings.card_pair_summary_total(pair.total))

        val widest = lines.maxOf { textPaint(100f, 0, CardFonts.display).measureText(it) }

        Sticker(
            lines,
            minOf(64f, 250f / widest * 100f),
            environment.palette.sticker.vivid,
            environment.palette.sticker.die
        )
    }

    override val description =
        "${Strings.pair_you()}: ${labels.number(pair.mine.volume.sent)}. " +
                "$peerName: ${labels.number(pair.theirs.volume.sent)}"

    private val half = Path()

    private fun factOf(
        value: Int,
        label: String,
        size: Float,
        maxWidth: Float,
        isRight: Boolean,
        x: Float,
        baseline: Float,
        format: (Int) -> String = labels::number
    ) = Fact(
        value,
        label,
        size,
        maxWidth,
        if (isRight) Paint.Align.RIGHT else Paint.Align.LEFT,
        x,
        baseline,
        format
    )

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time
        val hit = time - slap.landsAt
        val shake = if (hit > 0f) exp(-8f * hit) * sin(hit * 60f) * 6f else 0f

        fillStage(canvas, frame, environment.palette.plain().gradient.first())
        drawHalves(canvas, frame, (1 - Easing.outCubic(Span(0.2f, 0.7f).at(time))) * 400f)

        canvas.placed(0f, shake) {
            me.draw(canvas, lerp(-80f, 68f, Easing.outCubic(Span(0.5f, 0.5f).at(time))), 56f)
            peer.draw(canvas, lerp(440f, 292f, Easing.outCubic(Span(0.6f, 0.5f).at(time))), 568f)

            myFacts.forEach { it.draw(canvas, time - 0.8f) }
            theirFacts.forEach { it.draw(canvas, time - 1.1f) }

            if (slap.isVisible(time))
                sticker.draw(
                    canvas,
                    180f,
                    306f,
                    -14f + frame.tilt * 2f,
                    slap.scaleAt(time),
                    slap.liftAt(time)
                )

            pen.shockwave(canvas, 180f, 306f, 260f, hit / 0.65f, WHITE)
        }
    }

    private fun drawHalves(canvas: Canvas, frame: CardFrame, gap: Float) {
        val left = -frame.sideBleed
        val right = STAGE_WIDTH + frame.sideBleed

        // линия разреза продолжается за края карточки с тем же наклоном
        val slope = (CUT_RIGHT - CUT_LEFT) / STAGE_WIDTH
        val leftY = CUT_LEFT + slope * left
        val rightY = CUT_LEFT + slope * right

        half.rewind()
        half.moveTo(left - gap, -frame.topBleed)
        half.lineTo(right - gap, -frame.topBleed)
        half.lineTo(right - gap, rightY)
        half.lineTo(left - gap, leftY)
        half.close()
        pen.shape(canvas, half, colors.mine)

        half.rewind()
        half.moveTo(right + gap, STAGE_HEIGHT + frame.bottomBleed)
        half.lineTo(left + gap, STAGE_HEIGHT + frame.bottomBleed)
        half.lineTo(left + gap, leftY)
        half.lineTo(right + gap, rightY)
        half.close()
        pen.shape(canvas, half, colors.theirs)
    }
}
