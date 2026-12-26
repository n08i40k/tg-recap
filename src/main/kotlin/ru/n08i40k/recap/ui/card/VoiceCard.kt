package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import ru.n08i40k.recap.core.message.MessageKind
import ru.n08i40k.recap.core.palette.CardTone
import ru.n08i40k.recap.i18n.Strings
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

internal class VoiceCard private constructor(
    environment: CardEnvironment,
    private val sides: List<Side>
) : RecapCard(environment) {
    class Side(val kind: MessageKind, val count: Int, val seconds: Int)

    companion object {
        private const val MIN_SECONDS = 10 * 60

        private const val WIDTH = 316f
        private const val HEIGHT = 204f
        private const val CENTER_Y = 236f

        private const val FIRST_SIDE = 0.8f
        private const val FIRST_SECONDS = 3f
        private const val FLIP_AT = 4.2f
        private const val FLIP_SECONDS = 0.7f
        private const val SECOND_SIDE = 5f
        private const val SECOND_SECONDS = 2.2f

        private const val SHELL_DARK = 0xFF241820.toInt()
        private const val PAPER = 0xFFF7EEF3.toInt()
        private const val INK = 0xFF2A1621.toInt()
        private const val HOLE = 0xFF140B10.toInt()
        private const val TAPE = 0xFF5D3D49.toInt()

        fun create(environment: CardEnvironment): VoiceCard? {
            val media = environment.report.media

            val sides = listOf(
                Side(MessageKind.VOICE, media.sentByKind[MessageKind.VOICE] ?: 0, media.sentVoiceSeconds),
                Side(
                    MessageKind.ROUND_VIDEO,
                    media.sentByKind[MessageKind.ROUND_VIDEO] ?: 0,
                    media.sentRoundSeconds
                )
            )

            return if (sides.sumOf { it.seconds } >= MIN_SECONDS)
                VoiceCard(environment, sides.filter { it.seconds > 0 })
            else
                null
        }
    }

    private class Print(val title: String, val caption: String, val stripe: Int, val stripeDark: Int)

    override val key = "voice"
    override val palette = environment.palette.solid(CardTone.ACCENT)

    private val labels = environment.labels
    private val hasFlip = sides.size > 1
    private val endsAt = if (hasFlip) SECOND_SIDE + SECOND_SECONDS else FIRST_SIDE + FIRST_SECONDS

    override val settledAt = endsAt + 1f

    override val hapticBeats = buildList {
        add(HapticBeat(0.35f, 0.6f))
        repeat(10) { add(HapticBeat(FIRST_SIDE + 0.3f + it * 0.26f, 0.1f)) }

        if (hasFlip) {
            add(HapticBeat(FLIP_AT, 0.7f))
            add(HapticBeat(FLIP_AT + FLIP_SECONDS, 0.9f))
        }
    }

    private val prints = sides.map { side ->
        if (side.kind == MessageKind.VOICE)
            Print(
                Strings.title_voice(),
                Strings.card_voice_count(side.count),
                palette.outBubble,
                environment.palette.sticker.deep
            )
        else
            Print(
                Strings.title_rounds(),
                Strings.card_voice_rounds_count(side.count),
                environment.palette.companion(150.0, 0.62),
                environment.palette.companion(150.0, 0.42)
            )
    }

    private val titles = prints.map { title(null, it.title, LetterMotions.sounding) }

    private val sideLabels = listOf(Strings.card_voice_side_a(), Strings.card_voice_side_b())
        .map { Label(it, 31f, INK, CardFonts.display) }

    private val paperLabels = prints.map {
        Label(
            "${it.title.lowercase()} ${labels.periodName.lowercase()}",
            18f,
            INK,
            CardFonts.regular,
            maxWidth = 214f
        )
    }

    private val timePaint = textPaint(58f, palette.text, CardFonts.condensed)
    private val countLabels = prints.map { Label(it.caption, 20f, palette.text, CardFonts.regular) }

    private val total = caption(
        environment.phrasing.pick(
            "voice.total",
            Strings.card_voice_total(labels.duration(sides.sumOf { it.seconds }))
        ),
        endsAt + 0.2f,
        18f
    ).takeIf { hasFlip }

    override val description =
        sides.indices.joinToString { "${prints[it].title}: ${labels.duration(sides[it].seconds)}" }

    private val shell = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f,
            -HEIGHT / 2,
            0f,
            HEIGHT / 2,
            intArrayOf(0xFF5A4450.toInt(), 0xFF35252F.toInt(), SHELL_DARK),
            floatArrayOf(0f, 0.12f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    private val foot = Path().apply {
        moveTo(-104f, HEIGHT / 2)
        lineTo(-92f, 60f)
        lineTo(92f, 60f)
        lineTo(104f, HEIGHT / 2)
        close()
    }

    private val glare = Path().apply {
        moveTo(-60f, -HEIGHT / 2)
        lineTo(-10f, -HEIGHT / 2)
        lineTo(-90f, HEIGHT / 2)
        lineTo(-140f, HEIGHT / 2)
        close()
    }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time
        val flip = if (hasFlip) Easing.inOut(Span(FLIP_AT, FLIP_SECONDS).at(time)) else 0f
        val side = if (flip > 0.5f) 1 else 0

        val progress =
            if (side == 0)
                Easing.inOut(Span(FIRST_SIDE, FIRST_SECONDS).at(time))
            else
                Easing.inOut(Span(SECOND_SIDE, SECOND_SECONDS).at(time))

        val isRunning = progress > 0f && progress < 1f

        titles[side].draw(canvas, if (side == 0) time else time - FLIP_AT - FLIP_SECONDS / 2)

        val drop = lerp(-160f, CENTER_Y, springAt(time - 0.1f, 6f, 10f))
        val shakeX = if (isRunning) noise(time * 50) * 0.7f else 0f
        val shakeY = if (isRunning) noise(time * 43) * 0.5f else 0f
        val turn = abs(cos(flip * PI.toFloat())).coerceAtLeast(0.02f)

        canvas.placed(
            180f + shakeX,
            drop - sin(flip * PI.toFloat()) * 36f + shakeY,
            frame.tilt * 3f,
            turn,
            1f
        ) { drawCassette(canvas, side, progress, frame.tilt) }

        drawCounter(canvas, side, progress, time, 1 - sin(flip * PI.toFloat()))
        drawWave(canvas, time, isRunning)
        total?.draw(canvas, time, SIDE, 616f)
    }

    private fun drawCassette(canvas: Canvas, side: Int, progress: Float, tilt: Float) {
        val print = prints[side]

        for (layer in 1..4)
            pen.box(
                canvas,
                -WIDTH / 2 - layer,
                -HEIGHT / 2 + 8f + layer * 2,
                WIDTH + layer * 2,
                HEIGHT,
                16f,
                BLACK,
                0.09f
            )

        canvas.drawRoundRect(-WIDTH / 2, -HEIGHT / 2, WIDTH / 2, HEIGHT / 2, 14f, 14f, shell)
        pen.box(canvas, -WIDTH / 2 + 12f, -HEIGHT / 2 + 1f, WIDTH - 24f, 1.4f, 0.7f, WHITE, 0.3f)

        for (x in listOf(-146f, 146f))
            for (y in listOf(-90f, 90f)) {
                pen.circle(canvas, x, y, 5.2f, HOLE)
                pen.circle(canvas, x, y, 3.8f, 0xFF8C7683.toInt())
                pen.line(canvas, x - 2f, y - 2f, x + 2f, y + 2f, 1.2f, HOLE)
            }

        pen.box(canvas, -134f, -84f, 268f, 132f, 8f, PAPER)
        pen.box(canvas, -134f, -24f, 268f, 13f, 0f, print.stripe)
        pen.box(canvas, -134f, -11f, 268f, 6f, 0f, 0xFFD9A94E.toInt())
        pen.box(canvas, -134f, -5f, 268f, 7f, 0f, print.stripeDark)
        pen.line(canvas, -94f, -61f, 124f, -61f, 1f, INK, 0.25f)
        pen.line(canvas, -94f, -39f, 124f, -39f, 1f, INK, 0.25f)
        sideLabels[side].draw(canvas, -122f, -46f)
        paperLabels[side].draw(canvas, -92f, -45f)

        drawWindow(canvas, progress)

        pen.shape(canvas, foot, 0xFF3D2B36.toInt())
        pen.line(canvas, -99f, 99f, 99f, 99f, 2.4f, 0xFF6B4A5C.toInt())

        for ((x, y, radius) in listOf(Triple(70f, 81f, 6f), Triple(34f, 87f, 4f))) {
            pen.circle(canvas, x, y, radius, HOLE)
            pen.circle(canvas, -x, y, radius, HOLE)
        }

        canvas.placed(tilt * 46f, 0f) { pen.shape(canvas, glare, WHITE, 0.09f) }
    }

    private fun drawWindow(canvas: Canvas, progress: Float) {
        pen.box(canvas, -94f, -18f, 188f, 58f, 29f, HOLE)

        canvas.save()
        canvas.clipRect(-45f, -13f, 45f, 35f)
        pen.box(canvas, -45f, -13f, 90f, 48f, 4f, 0xFF0C0609.toInt())
        drawReel(canvas, -62f, lerp(52f, 25f, progress))
        drawReel(canvas, 62f, lerp(25f, 52f, progress))
        canvas.restore()

        for (centerX in listOf(-62f, 62f)) {
            pen.circle(canvas, centerX, 11f, 18f, PAPER)
            pen.circle(canvas, centerX, 11f, 11.5f, HOLE)

            for (tooth in 0 until 6) {
                val angle = tooth * PI.toFloat() / 3 + progress * 52f

                pen.line(
                    canvas,
                    centerX + cos(angle) * 11.5f,
                    11f + sin(angle) * 11.5f,
                    centerX + cos(angle) * 7f,
                    11f + sin(angle) * 7f,
                    3.4f,
                    PAPER
                )
            }
        }
    }

    private fun drawReel(canvas: Canvas, centerX: Float, radius: Float) {
        pen.circle(canvas, centerX, 11f, radius, TAPE)

        for (ring in 1..6)
            pen.ring(canvas, centerX, 11f, radius - ring * 4f, 1f, HOLE, 0.3f)
    }

    private fun drawCounter(canvas: Canvas, side: Int, progress: Float, time: Float, visibility: Float) {
        val alpha = Span(0.6f, 0.3f).at(time) * visibility

        timePaint.color = withAlpha(palette.text, alpha)
        canvas.drawText(labels.duration((sides[side].seconds * progress).toInt()), SIDE, 432f, timePaint)
        countLabels[side].draw(canvas, SIDE, 462f, alpha)
    }

    private fun drawWave(canvas: Canvas, time: Float, isRunning: Boolean) {
        val loudness = if (isRunning) 1f else 0.18f

        for (bar in 0 until 44) {
            val height = 4f + 44f * loudness * abs(noise(bar * 1.3f + time * 9f * if (isRunning) 1f else 0.25f))

            pen.box(canvas, SIDE + bar * 7.15f, 532f - height / 2, 4f, height, 2f, palette.text)
        }
    }
}