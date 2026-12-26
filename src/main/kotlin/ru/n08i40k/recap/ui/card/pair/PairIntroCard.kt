package ru.n08i40k.recap.ui.card.pair

import android.graphics.Canvas
import ru.n08i40k.recap.core.palette.CardTone
import ru.n08i40k.recap.core.report.PairReport
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.BLACK
import ru.n08i40k.recap.ui.card.CardEnvironment
import ru.n08i40k.recap.ui.card.CardFonts
import ru.n08i40k.recap.ui.card.CardFrame
import ru.n08i40k.recap.ui.card.Charge
import ru.n08i40k.recap.ui.card.Easing
import ru.n08i40k.recap.ui.card.HapticBeat
import ru.n08i40k.recap.ui.card.LetterMotions
import ru.n08i40k.recap.ui.card.Slap
import ru.n08i40k.recap.ui.card.Span
import ru.n08i40k.recap.ui.card.Sticker
import ru.n08i40k.recap.ui.card.lerp
import ru.n08i40k.recap.ui.card.noise
import ru.n08i40k.recap.ui.card.springAt
import ru.n08i40k.recap.ui.card.textPaint

internal class PairIntroCard(environment: CardEnvironment, pair: PairReport) : PairCard(environment, pair) {
    private companion object {
        const val PHOTO_RADIUS = 104f
        const val START_SCALE = 0.12f
        const val CHARGED_SCALE = 0.84f
        const val MAX_SIZE = 104f
        const val TREMBLE = 3f
    }

    override val key = "intro"
    override val palette = environment.palette.solid(CardTone.ACCENT)

    private val mySlap = Slap(0.3f)
    private val peerSlap = Slap(0.75f)
    private val charge = Charge(1.5f, 2f)

    override val settledAt = charge.end + 1.2f
    override val hapticBeats =
        listOf(HapticBeat(mySlap.landsAt, 0.7f), HapticBeat(peerSlap.landsAt, 0.9f)) + charge.beats

    private val me = Avatar(isMine = true, PHOTO_RADIUS)
    private val peer = Avatar(isMine = false, PHOTO_RADIUS)

    override val images = listOf(me.image, peer.image)

    private val names = Strings.pair_names(peerName)
    private val title = title(Strings.title_pair_intro_lead(), names, LetterMotions.blastedAt(charge.end))

    private val period = Sticker(
        listOf(labels.periodName),
        minOf(
            MAX_SIZE,
            286f / textPaint(100f, 0, CardFonts.display).measureText(labels.periodName) * 100f
        ),
        environment.palette.sticker.vivid,
        environment.palette.sticker.die
    )

    private val dates = caption(
        Strings.card_intro_dates(
            labels.dayAndMonth(pair.period.start),
            labels.dayAndMonth(pair.period.start.plusDays(pair.mine.completeness.elapsedDays - 1L))
        ),
        charge.end + 0.2f
    )

    override val description = "${Strings.title_pair_intro_lead()}. $names, ${labels.periodName}"

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time
        val bump = springAt(time - peerSlap.landsAt, 6f, 12f)
        val kick = charge.kickAt(time).takeIf { time < charge.end } ?: 0f

        drawPhoto(canvas, me, mySlap, 116f - 10f * bump, 214f - 10f * bump, -8f - 4f * bump, kick, frame)
        drawPhoto(canvas, peer, peerSlap, 246f, 338f, 7f, kick, frame)

        pen.shockwave(canvas, 116f, 214f, 170f, Span(mySlap.landsAt, 0.65f).at(time), palette.text)
        pen.shockwave(canvas, 246f, 338f, 180f, Span(peerSlap.landsAt, 0.65f).at(time), palette.text)

        drawPeriod(canvas, time)
        pen.shockwave(canvas, 180f, 494f, 250f, Span(charge.end, 0.65f).at(time), palette.text)

        title.draw(canvas, time)
        dates.draw(canvas, time, SIDE, 610f)
    }

    private fun drawPhoto(
        canvas: Canvas,
        photo: Avatar,
        slap: Slap,
        x: Float,
        y: Float,
        rotation: Float,
        kick: Float,
        frame: CardFrame
    ) {
        if (!slap.isVisible(frame.time))
            return

        val lift = slap.liftAt(frame.time)
        val scale = slap.scaleAt(frame.time) * (1 + kick * 0.25f)

        for (layer in 1..5)
            pen.circle(
                canvas,
                x,
                y + 3f + lift * 20f,
                (PHOTO_RADIUS * RING_SCALE + layer * (1.2f + lift * 4f)) * scale,
                BLACK,
                0.06f
            )

        photo.draw(canvas, x, y, scale, rotation = rotation + frame.tilt * 2f)
    }

    private fun drawPeriod(canvas: Canvas, time: Float) {
        val progress = charge.progressAt(time)

        if (progress <= 0f)
            return

        val isCharged = time >= charge.end

        val scale =
            if (isCharged)
                lerp(CHARGED_SCALE, 1f, springAt(time - charge.end + 1e-4f, 9f, 20f))
            else
                lerp(START_SCALE, CHARGED_SCALE, Easing.smooth(progress)) * (1 + charge.kickAt(time))

        val tremble = if (isCharged) 0f else TREMBLE * progress * progress

        period.draw(
            canvas,
            180f + tremble * noise(time * 47f),
            494f + tremble * noise(time * 52f),
            -5f + tremble * noise(time * 39f),
            scale
        )
    }
}
