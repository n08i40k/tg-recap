package ru.n08i40k.recap.ui.card.channel

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.Layout
import ru.n08i40k.recap.core.palette.CardTone
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.CardEnvironment
import ru.n08i40k.recap.ui.card.CardFonts
import ru.n08i40k.recap.ui.card.CardFrame
import ru.n08i40k.recap.ui.card.Easing
import ru.n08i40k.recap.ui.card.HapticBeat
import ru.n08i40k.recap.ui.card.LetterMotions
import ru.n08i40k.recap.ui.card.Span
import ru.n08i40k.recap.ui.card.WHITE
import ru.n08i40k.recap.ui.card.lerp
import ru.n08i40k.recap.ui.card.mix
import ru.n08i40k.recap.ui.card.placed
import ru.n08i40k.recap.ui.card.textPaint
import ru.n08i40k.recap.ui.card.withAlpha
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

internal class ChannelBellCard private constructor(
    environment: CardEnvironment,
    content: ChannelContent,
    private val share: Double
) : ChannelCard(environment, content) {
    companion object {
        private const val RINGS_AT = 2.6f
        private const val FILL_SECONDS = 2f
        private const val BELL_BOTTOM = 214f
        private const val BELL_HEIGHT = 232f
        private const val WAVES = 4

        fun create(environment: CardEnvironment, content: ChannelContent): ChannelBellCard? =
            content.report.audience?.notificationsShare
                ?.let { ChannelBellCard(environment, content, it) }
    }

    override val key = "channel_bell"
    override val palette = environment.palette.solid(CardTone.VIVID)
    override val settledAt = RINGS_AT + 1.8f
    override val hapticBeats =
        List(6) { HapticBeat(RINGS_AT + it * 0.3f, 1f - it * 0.14f, isBurst = it == 0) }

    private val title = title(
        Strings.title_channel_bell_lead(),
        Strings.title_channel_bell_main(),
        LetterMotions.ringing
    )

    private val sharePaint = textPaint(130f, palette.text, CardFonts.condensed)
        .apply { textAlign = Paint.Align.CENTER }

    private val muted = caption(
        Strings.card_channel_bell_muted(labels.percent(1 - share)),
        RINGS_AT + 0.3f,
        19f,
        alignment = Layout.Alignment.ALIGN_CENTER
    )

    private val glass = mix(palette.gradient.first(), WHITE, 0.26f)

    private val bell = Path().apply {
        moveTo(-122f, 206f)
        quadTo(-84f, 164f, -84f, 92f)
        quadTo(-80f, 0f, -16f, -4f)
        arcTo(RectF(-16f, -30f, 16f, 2f), 135f, 270f)
        quadTo(80f, 0f, 84f, 92f)
        quadTo(84f, 164f, 122f, 206f)
        quadTo(0f, 226f, -122f, 206f)
        close()
    }

    private val shine = Path().apply {
        moveTo(-58f, 110f)
        quadTo(-60f, 50f, -34f, 26f)
    }

    private val liquid = Path()

    override val description =
        "${Strings.title_channel_bell_lead()} ${Strings.title_channel_bell_main()}: ${labels.percent(share)}"

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time
        val seconds = time - RINGS_AT
        val filled = Easing.outCubic(Span(0.4f, FILL_SECONDS).at(time))
        val strength = if (seconds > 0f) exp(-seconds * 0.6f) else 0f
        val swing = sin(seconds * 7) * 0.24f * strength
        val clapper = sin(seconds * 7 - 0.9f) * 0.5f * strength

        if (seconds > 0f)
            drawWaves(canvas, seconds)

        canvas.placed(180f, 128f, degrees(swing)) {
            canvas.placed(0f, 60f, degrees(clapper)) {
                pen.circle(canvas, 0f, 160f, 24f, WHITE)
            }

            pen.shape(canvas, bell, glass)
            drawLiquid(canvas, time, filled, swing)

            pen.stroke.color = withAlpha(WHITE, 0.35f)
            pen.stroke.strokeWidth = 7f
            canvas.drawPath(shine, pen.stroke)
        }

        val pulse = if (seconds > 0f) 1 + 0.14f * exp(-seconds * 5) else 1f

        canvas.placed(180f, 508f, scaleX = pulse) {
            canvas.drawText(labels.percent(share * filled), 0f, 0f, sharePaint)
        }

        title.draw(canvas, time)
        muted.draw(canvas, time, SIDE, 582f)
    }

    private fun degrees(radians: Float): Float =
        Math.toDegrees(radians.toDouble()).toFloat()

    // жидкость остаётся горизонтальной, даже когда колокол качается
    private fun drawLiquid(canvas: Canvas, time: Float, filled: Float, swing: Float) {
        val level = BELL_BOTTOM - BELL_HEIGHT * share.toFloat() * filled

        canvas.save()
        canvas.clipPath(bell)
        canvas.rotate(-degrees(swing))

        liquid.rewind()
        liquid.moveTo(-200f, 300f)

        for (x in -200..200 step 8)
            liquid.lineTo(x.toFloat(), level + sin(x * 0.05f + time * 5) * (4f + 18f * abs(swing)))

        liquid.lineTo(200f, 300f)
        liquid.close()
        pen.shape(canvas, liquid, WHITE)

        canvas.restore()
    }

    private fun drawWaves(canvas: Canvas, seconds: Float) {
        for (index in 0 until WAVES) {
            val spread = (seconds * 0.75f + index / WAVES.toFloat()) % 1f
            val radius = 136f + spread * 90f

            pen.stroke.color = withAlpha(WHITE, (1 - spread) * exp(-seconds * 0.3f) * 0.8f)
            pen.stroke.strokeWidth = lerp(7f, 2f, spread)

            for (start in listOf(-26f, 154f))
                canvas.drawArc(
                    180f - radius,
                    230f - radius,
                    180f + radius,
                    230f + radius,
                    start,
                    52f,
                    false,
                    pen.stroke
                )
        }
    }
}