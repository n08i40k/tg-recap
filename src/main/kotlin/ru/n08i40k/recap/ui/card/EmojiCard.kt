package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import ru.n08i40k.recap.core.palette.CardTone
import ru.n08i40k.recap.core.report.TermStats
import ru.n08i40k.recap.i18n.Strings
import kotlin.math.pow
import kotlin.math.sin

internal class EmojiCard private constructor(
    environment: CardEnvironment,
    private val emojis: List<TermStats>
) : RecapCard(environment) {
    companion object {
        private const val MAX_EMOJIS = 6
        private const val PARADE_SIZE = 50f
        private const val MIN_COUNT = 50

        private const val LANES = 7
        private const val LANE_STEP = 82f
        private const val PARADE_STEP = 66f

        private const val REVEAL_AT = 1.7f
        private const val COUNT_START = REVEAL_AT + 0.6f
        private const val LANDING_INTERVAL = 0.16f
        private const val COUNT_SIZE = 58f

        private val SPOTS = listOf(
            Spot(x = 178f, y = 262f, size = 186f, rotation = -4f),
            Spot(x = 82f, y = 446f, size = 122f, rotation = -9f),
            Spot(x = 268f, y = 476f, size = 108f, rotation = 8f),
            Spot(x = 158f, y = 574f, size = 86f, rotation = 5f),
            Spot(x = 52f, y = 584f, size = 72f, rotation = -6f),
            Spot(x = 310f, y = 594f, size = 66f, rotation = -8f)
        )

        fun create(environment: CardEnvironment): EmojiCard? {
            val emojis = environment.report.expression.emojis

            return emojis
                .takeIf { all -> all.sumOf { it.count } >= MIN_COUNT }
                ?.let { EmojiCard(environment, it.take(MAX_EMOJIS)) }
        }
    }

    private class Spot(val x: Float, val y: Float, val size: Float, val rotation: Float)

    override val key = "emojis"
    override val palette = environment.palette.solid(CardTone.ACCENT)

    private val labels = environment.labels
    private val colors = environment.palette.sticker
    private val top = emojis.first()
    private val charge = Charge(COUNT_START, 1.3f)

    private val landings = emojis.indices.drop(1).map { charge.end + 0.1f + it * LANDING_INTERVAL }

    override val settledAt = charge.end + emojis.size * LANDING_INTERVAL + 1.3f
    override val hapticBeats =
        listOf(HapticBeat(REVEAL_AT + 0.15f, 0.7f)) +
                charge.beats +
                landings.map { HapticBeat(it + 0.1f, 0.4f) }

    private val title =
        title(Strings.title_emojis_lead(), Strings.title_emojis_main(), LetterMotions.hopping)

    private val parade = emojis.map { EmojiImage(environment, iconOf(it.term), PARADE_SIZE, palette.text) }

    private val heroes = emojis.mapIndexed { index, emoji ->
        EmojiImage(environment, iconOf(emoji.term), SPOTS[index].size, palette.text)
    }

    override val images = parade + heroes

    private val counts = emojis.drop(1).mapIndexed { index, emoji ->
        Sticker(
            listOf(labels.number(emoji.count)),
            SPOTS[index + 1].size * 0.27f,
            colors.deep,
            colors.die
        )
    }

    private var countValue = -1
    private var count = Sticker(listOf("0"), COUNT_SIZE, colors.vivid, colors.die)

    override val description =
        "${Strings.title_emojis_lead()} ${Strings.title_emojis_main()}: ${labels.number(top.count)}"

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time
        val revealed = Easing.inOut(Span(REVEAL_AT, 0.8f).at(time))

        drawParade(canvas, time, revealed, frame)

        if (time > REVEAL_AT) {
            title.draw(canvas, time - REVEAL_AT)
            drawMain(canvas, time, frame.tilt)
            landings.forEachIndexed { index, at -> drawHero(canvas, index + 1, time, at, frame.tilt) }
        }
    }

    private fun drawParade(canvas: Canvas, time: Float, revealed: Float, frame: CardFrame) {
        val alpha = 1 - revealed

        if (alpha <= 0f)
            return

        val length = PARADE_STEP * 8
        val rush = time * 30f + Easing.outCubic(Span(0f, 1.6f).at(time)) * 130f

        for (lane in 0..LANES) {
            val direction = if (lane % 2 == 0) -1 else 1
            val y = 34f + lane * LANE_STEP + revealed * 26f * if (lane * LANE_STEP < SPOTS.first().y) -1 else 1

            for (place in 0 until 8) {
                val shift = ((place * PARADE_STEP + direction * rush) % length + length) % length
                val x = shift - 80f
                val image = parade[(lane + place) % parade.size]

                if (x in -30f - frame.sideBleed..STAGE_WIDTH + 30f + frame.sideBleed)
                    image.draw(canvas, x, y, rotation = sin(time * 3 + place + lane) * 7f, alpha = alpha)
            }
        }
    }

    private fun hopOf(index: Int, time: Float): Float =
        sin(time * 2.4f - index * 1.05f).coerceAtLeast(0f).pow(6)

    private fun drawMain(canvas: Canvas, time: Float, tilt: Float) {
        val spot = SPOTS.first()
        val pop = springAt(time - REVEAL_AT - 0.05f, 6f, 11f)
        val kick = charge.kickAt(time)
        val progress = charge.progressAt(time)
        val hop = if (progress >= 1f) hopOf(0, time) else 0f

        pen.shockwave(canvas, spot.x, spot.y, 260f, Span(REVEAL_AT + 0.1f, 0.7f).at(time), palette.text)
        pen.shockwave(canvas, spot.x, spot.y, 300f, Span(charge.end, 0.7f).at(time), palette.text)

        heroes.first().draw(
            canvas,
            spot.x,
            spot.y - hop * 10f,
            pop * (1 + kick * 0.5f),
            spot.rotation + sin(time * 2) * 3f + tilt * 4f
        )

        if (progress <= 0f)
            return

        val value = (top.count * progress * progress).toInt()

        if (value != countValue) {
            countValue = value
            count = Sticker(listOf(labels.number(value)), COUNT_SIZE, colors.vivid, colors.die)
        }

        val scale =
            if (progress >= 1f)
                lerp(0.86f, 1f, springAt(time - charge.end + 1e-4f, 9f, 18f))
            else
                lerp(0.5f, 0.9f, progress) * (1 + kick)

        count.draw(canvas, spot.x + 86f, spot.y + 82f, 6f * progress + tilt, scale)
    }

    private fun drawHero(canvas: Canvas, index: Int, time: Float, landsAt: Float, tilt: Float) {
        val seconds = time - landsAt

        if (seconds <= 0f)
            return

        val spot = SPOTS[index]
        val flight = springAt(seconds, 7f, 12f)
        val hop = hopOf(index, time) * Easing.smooth((seconds - 0.8f).coerceIn(0f, 1f))
        val side = if (spot.x < STAGE_WIDTH / 2) -1 else 1

        heroes[index].draw(
            canvas,
            lerp(spot.x + side * 150f, spot.x, flight),
            lerp(spot.y + 90f, spot.y, flight) - hop * 9f,
            lerp(0.4f, 1f, flight),
            lerp(side * 50f, spot.rotation, flight) + tilt * 3f
        )

        counts[index - 1].draw(
            canvas,
            spot.x + spot.size * 0.34f,
            spot.y + spot.size * 0.4f,
            -spot.rotation * 0.6f,
            springAt(seconds - 0.25f, 9f, 16f)
        )
    }
}
