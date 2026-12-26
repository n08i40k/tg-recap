package ru.n08i40k.recap.ui.card.pair

import android.graphics.Canvas
import android.graphics.Path
import kotlin.math.cos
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
import ru.n08i40k.recap.ui.card.LetterMotions
import ru.n08i40k.recap.ui.card.Span
import ru.n08i40k.recap.ui.card.WHITE
import ru.n08i40k.recap.ui.card.lerp
import ru.n08i40k.recap.ui.card.placed
import ru.n08i40k.recap.ui.card.scatter
import ru.n08i40k.recap.ui.card.withAlpha

internal class PairVolumeCard(environment: CardEnvironment, pair: PairReport) : PairCard(environment, pair) {
    private companion object {
        const val FIRST_HIT = 0.75f
        const val LAST_HIT = 3.55f
        const val FLIGHT_SECONDS = 0.3f
        const val FINALE = 3.75f

        const val MIDDLE = 338f
        const val SWING = 240f
        const val STEP = 5f
    }

    private class Hit(val time: Float, val x: Float, val isMine: Boolean, val seed: Int) {
        val direction = if (isMine) 1f else -1f
    }

    override val key = "volume"
    override val palette = environment.palette.plate(colors.theirs, colors.ink)

    private val mySent = pair.mine.volume.sent
    private val theirSent = pair.theirs.volume.sent
    private val myShare = mySent / pair.total.toFloat()
    private val border = (MIDDLE - (myShare - 0.5f) * SWING).coerceIn(276f, 400f)

    private val hits = buildList {
        var time = FIRST_HIT
        var index = 0

        while (time < LAST_HIT) {
            val isMine = scatter(index * 3 + 2) < myShare

            add(Hit(time, 40f + scatter(index * 5 + 1) * 280f, isMine, index))
            time += lerp(0.3f, 0.1f, (time - FIRST_HIT) / (LAST_HIT - FIRST_HIT))
            index++
        }
    }

    override val settledAt = FINALE + 1.4f
    override val hapticBeats =
        hits.map { HapticBeat(it.time, 0.3f) } + HapticBeat(FINALE, 1f, isBurst = true)

    private val me = Avatar(isMine = true, 34f)
    private val peer = Avatar(isMine = false, 34f)

    override val images = listOf(me.image, peer.image)

    private val total = Strings.pair_messages(pair.total, labels.number(pair.total))
    private val title = title(Strings.title_pair_volume_lead(), total, LetterMotions.blastedAt(FINALE))

    private val myPaint = fittedPaint(labels.number(mySent), 96f, 218f, colors.ink)
    private val theirPaint = fittedPaint(labels.number(theirSent), 96f, 218f, colors.ink)
    private val myLabel = Label(Strings.pair_you(), 21f, colors.ink, CardFonts.regular)
    private val theirLabel = Label(peerName, 21f, colors.ink, CardFonts.regular, maxWidth = 230f)

    private val daily = caption(
        Strings.card_pair_volume_daily(
            labels.number(maxOf(1, pair.total / pair.mine.completeness.elapsedDays.coerceAtLeast(1)))
        ),
        FINALE + 0.25f
    )

    override val description =
        "$total. ${Strings.pair_you()}: ${labels.number(mySent)}. $peerName: ${labels.number(theirSent)}"

    private val area = Path()

    private fun borderAt(x: Float, time: Float): Float {
        var y = lerp(MIDDLE, border, Easing.inOut(Span(FIRST_HIT, FINALE - FIRST_HIT).at(time)))

        for (hit in hits) {
            val age = time - hit.time

            if (age !in 0f..1.4f)
                continue

            val offset = (x - hit.x) / 52f
            val dent = 42f * exp(-5f * age) * cos(17f * age) * exp(-offset * offset)

            y -= hit.direction * (20f * exp(-3f * age) + dent)
        }

        return y + sin(x * 0.035f + time * 3f) * 3f
    }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time
        val entrance = Easing.outCubic(Span(0.05f, 0.5f).at(time))
        val bottom = STAGE_HEIGHT + frame.bottomBleed

        fillStage(canvas, frame, colors.theirs)
        drawMySide(canvas, frame, entrance, bottom)
        hits.forEach { drawHit(canvas, it, time, frame) }

        drawSide(canvas, time, isMine = false, 212f)
        drawSide(canvas, time, isMine = true, 484f)
        drawFlash(canvas, frame)

        title.draw(canvas, time)
        daily.draw(canvas, time, SIDE, 610f)
    }

    private fun drawMySide(canvas: Canvas, frame: CardFrame, entrance: Float, bottom: Float) {
        val left = -frame.sideBleed
        val right = STAGE_WIDTH + frame.sideBleed
        var x = left

        area.rewind()
        area.moveTo(left, bottom)

        while (x < right + STEP) {
            area.lineTo(x, lerp(bottom, borderAt(x, frame.time), entrance))
            x += STEP
        }

        area.lineTo(right, bottom)
        area.close()
        pen.shape(canvas, area, colors.mine)
    }

    private fun drawHit(canvas: Canvas, hit: Hit, time: Float, frame: CardFrame) {
        val flight = (time - hit.time + FLIGHT_SECONDS) / FLIGHT_SECONDS
        val age = time - hit.time

        if (flight > 0f && flight < 1f) {
            val from = if (hit.isMine) STAGE_HEIGHT + frame.bottomBleed + 20f else -frame.topBleed - 20f
            val to = borderAt(hit.x, time) + hit.direction * 10f

            canvas.placed(hit.x, lerp(from, to, flight), (scatter(hit.seed) - 0.5f) * 28f) {
                pen.box(canvas, -24f, -13f, 48f, 26f, 13f, WHITE)
                pen.box(canvas, -14f, -3f, 28f, 5f, 2.5f, if (hit.isMine) colors.mine else colors.theirs)
            }
        }

        if (age !in 0f..0.6f)
            return

        val spread = Easing.outCubic(age / 0.6f)

        for (drop in 0 until 9) {
            val angle = -hit.direction * (0.3f + scatter(drop + hit.seed * 11) * 2.5f)
            val distance = 90f * (0.4f + scatter(drop * 3 + hit.seed)) * spread

            pen.circle(
                canvas,
                hit.x + cos(angle) * distance,
                borderAt(hit.x, time) + sin(angle) * distance + age * age * 120f,
                5f * (1 - age / 0.8f),
                WHITE,
                1 - age / 0.6f
            )
        }
    }

    private fun drawSide(canvas: Canvas, time: Float, isMine: Boolean, baseline: Float) {
        val progress = Span(FIRST_HIT, FINALE - FIRST_HIT).at(time)
        val counted = progress * progress * (3 - 2 * progress)
        val value = if (isMine) mySent else theirSent
        val paint = if (isMine) myPaint else theirPaint

        val lastHit = hits.lastOrNull { it.isMine == isMine && it.time <= time }
        val pulse = lastHit?.let { exp(-9f * (time - it.time)) } ?: 0f
        val finish = if (time >= FINALE) 0.12f * exp(-5f * (time - FINALE)) else 0f
        val scale = 1 + 0.1f * pulse + finish
        val alpha = Span(0.35f, 0.3f).at(time)

        paint.color = withAlpha(colors.ink, alpha)
        canvas.placed(SIDE, baseline, scaleX = scale) {
            canvas.drawText(labels.number((value * counted).roundToInt()), 0f, 0f, paint)
        }

        (if (isMine) myLabel else theirLabel).draw(canvas, SIDE + 2f, baseline + 31f, alpha)
        (if (isMine) me else peer).draw(canvas, 304f, baseline - 35f, scale, alpha)
    }

    private fun drawFlash(canvas: Canvas, frame: CardFrame) {
        val progress = Span(FINALE, 0.5f).at(frame.time)

        if (progress <= 0f || progress >= 1f)
            return

        val half = 14f * (1 - progress)
        var x = -frame.sideBleed

        while (x < STAGE_WIDTH + frame.sideBleed) {
            val y = borderAt(x, frame.time)

            pen.box(canvas, x, y - half, STEP + 0.5f, half * 2, 0f, WHITE, 1 - progress)
            x += STEP
        }
    }
}
