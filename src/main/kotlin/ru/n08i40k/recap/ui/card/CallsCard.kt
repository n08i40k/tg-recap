package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.R
import ru.n08i40k.recap.core.palette.CardTone
import ru.n08i40k.recap.core.report.ChatDuration
import ru.n08i40k.recap.i18n.Strings
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

internal class CallsCard private constructor(
    environment: CardEnvironment,
    private val top: ChatDuration
) : RecapCard(environment) {
    companion object {
        private const val MIN_SECONDS = 10 * 60

        private const val AVATAR_Y = 206f
        private const val AVATAR_SIZE = 138f
        private const val NAME_Y = 326f
        private const val NAME_WIDTH = 304f
        private const val NAME_SIZE = 32f
        private const val MIN_NAME_SIZE = 24f
        private const val TIMER_Y = 356f

        private const val BUTTON_RADIUS = 28f
        private const val BUTTON_SPACING = 82f
        private const val BUTTONS_BOTTOM = 72f
        private const val ICON_HALF = 16
        private const val REFUSAL_SECONDS = 0.7f
        private const val DECLINE_COLOR = 0xFFF0504A.toInt()

        private const val WAVE_POINTS = 90
        private const val COUNT_START = 0.5f
        private const val COUNT_SECONDS = 3f
        private const val STATS_AT = 3.4f

        fun create(environment: CardEnvironment): CallsCard? {
            val report = environment.report

            if (report.calls.totalSeconds < MIN_SECONDS)
                return null

            val hiddenIds = report.people.top
                .filter { it.isNameHidden }
                .mapTo(HashSet()) { it.chatId }

            return report.calls.top
                .filter { it.chatId !in hiddenIds }
                .firstOrNull { environment.peers.nameOf(it.chatId).isNotEmpty() }
                ?.let { CallsCard(environment, it) }
        }
    }

    private enum class Button(val iconId: Int) {
        SPEAKER(R.drawable.calls_speaker),
        VIDEO(R.drawable.calls_video),
        MUTE(R.drawable.calls_unmute),
        END(R.drawable.calls_decline),
    }

    private class Glow(val x: Float, val y: Float, val radius: Float, val hueShift: Double, val lightness: Double)

    override val key = "calls"
    override val palette = environment.palette.solid(CardTone.VIVID)
    override val peerIds = listOf(top.chatId)
    override val settledAt = STATS_AT + 1.4f
    override val hapticBeats = listOf(HapticBeat(0.2f, 0.8f), HapticBeat(1.1f, 0.8f), HapticBeat(STATS_AT, 0.4f))

    private val labels = environment.labels
    private val calls = environment.report.calls
    private val avatar = PeerImage(environment, top.chatId, AVATAR_SIZE)

    override val images = listOf(avatar)

    private val title = title(null, Strings.title_calls(), LetterMotions.ringing)

    private val name = environment.peers.nameOf(top.chatId).let { text ->
        val width = textPaint(NAME_SIZE, 0, CardFonts.condensed).measureText(text)
        val size = (NAME_SIZE * NAME_WIDTH / width).coerceIn(MIN_NAME_SIZE, NAME_SIZE)

        Label(text, size, palette.text, align = Paint.Align.CENTER, maxWidth = NAME_WIDTH)
    }

    private val timerPaint = textPaint(21f, palette.text, CardFonts.regular)

    private val stats = listOf(
        labels.briefDuration(calls.totalSeconds) to Strings.card_calls_total(),
        labels.number(calls.count) to Strings.card_calls_count(calls.count),
        labels.briefDuration(calls.longest?.seconds ?: 0) to Strings.card_calls_longest()
    ).map { (value, label) ->
        Label(value, 27f, palette.text, align = Paint.Align.CENTER, maxWidth = 98f) to
                Label(
                    label,
                    13.5f,
                    palette.secondaryText,
                    CardFonts.regular,
                    Paint.Align.CENTER,
                    maxWidth = 98f
                )
    }

    private val buttonLabels = Button.entries.associateWith {
        val text = when (it) {
            Button.SPEAKER -> Strings.card_calls_speaker()
            Button.VIDEO -> Strings.card_calls_video()
            Button.MUTE -> Strings.card_calls_mute()
            Button.END -> Strings.card_calls_end()
        }

        Label(text, 13f, palette.text, CardFonts.regular, Paint.Align.CENTER, BUTTON_SPACING - 6f)
    }

    private val buttonIcons = Button.entries.associateWith {
        ApplicationLoader.applicationContext.getDrawable(it.iconId)!!.mutate().apply {
            setBounds(-ICON_HALF, -ICON_HALF, ICON_HALF, ICON_HALF)
            setTint(palette.text)
        }
    }

    private val glows = listOf(
        Glow(60f, 120f, 300f, 45.0, 0.62),
        Glow(330f, 330f, 280f, -40.0, 0.56),
        Glow(90f, 600f, 320f, 20.0, 0.34)
    ).map { glow ->
        val color = environment.palette.companion(glow.hueShift, glow.lightness)

        glow to Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                0f,
                0f,
                glow.radius,
                withAlpha(color, 0.75f),
                withAlpha(color, 0f),
                Shader.TileMode.CLAMP
            )
        }
    }

    private val wave = Path()
    private var buttonsY = STAGE_HEIGHT - BUTTONS_BOTTOM
    private var refusedAt = -10f

    override val description =
        "${Strings.title_calls()}: ${environment.peers.nameOf(top.chatId)}, ${labels.duration(top.seconds)}"

    private fun centerOf(button: Button): Float =
        STAGE_WIDTH / 2 + (button.ordinal - (Button.entries.size - 1) / 2f) * BUTTON_SPACING

    override fun onTap(x: Float, y: Float, time: Float): Boolean {
        if (abs(x - centerOf(Button.END)) > BUTTON_RADIUS + 8f || abs(y - buttonsY) > BUTTON_RADIUS + 8f)
            return false

        refusedAt = time

        return true
    }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time

        buttonsY = STAGE_HEIGHT + frame.bottomBleed - frame.bottomInset - BUTTONS_BOTTOM

        drawGlows(canvas, time)
        title.draw(canvas, time)
        drawWaves(canvas, time)

        avatar.draw(canvas, STAGE_WIDTH / 2, AVATAR_Y, springAt(time - 0.05f, 7f, 11f))
        name.draw(canvas, STAGE_WIDTH / 2, NAME_Y, Span(0.2f, 0.3f).at(time))

        drawTimer(canvas, time)
        drawStats(canvas, time, (TIMER_Y + buttonsY - BUTTON_RADIUS) / 2)
        Button.entries.forEach { drawButton(canvas, it, time) }
    }

    private fun drawGlows(canvas: Canvas, time: Float) =
        glows.forEachIndexed { index, (glow, paint) ->
            val angle = time * 0.35f + index * 2.1f

            canvas.placed(glow.x + cos(angle) * 34f, glow.y + sin(angle) * 34f) {
                canvas.drawCircle(0f, 0f, glow.radius, paint)
            }
        }

    private fun drawWaves(canvas: Canvas, time: Float) {
        for (layer in 1 downTo 0) {
            val radius = AVATAR_SIZE / 2 + 15f + layer * 19f
            val direction = if (layer == 0) 1f else -1f

            wave.rewind()

            for (point in 0 until WAVE_POINTS) {
                val angle = point * 2 * PI.toFloat() / WAVE_POINTS
                val ripple = sin(angle * 5 + direction * time * 1.7f) * 3.2f +
                        sin(angle * 3 - direction * time * 2.3f) * 3.4f
                val reach = radius + ripple + sin(time * 2.6f - layer) * 3f
                val x = STAGE_WIDTH / 2 + cos(angle) * reach
                val y = AVATAR_Y + sin(angle) * reach

                if (point == 0)
                    wave.moveTo(x, y)
                else
                    wave.lineTo(x, y)
            }

            wave.close()
            pen.shape(canvas, wave, palette.text, if (layer == 0) 0.16f else 0.09f)
        }
    }

    private fun drawTimer(canvas: Canvas, time: Float) {
        val seconds = (top.seconds * Easing.inOut(Span(COUNT_START, COUNT_SECONDS).at(time))).toInt()

        val text =
            if (top.seconds >= 3600)
                "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
            else
                "%02d:%02d".format(seconds / 60, seconds % 60)

        val barsWidth = 26f
        val left = (STAGE_WIDTH - barsWidth - timerPaint.measureText(text)) / 2

        for (bar in 0..3) {
            val height = 5f + bar * 3f

            pen.box(canvas, left + bar * 4.6f, TIMER_Y - height, 3.2f, height, 1.2f, palette.text)
        }

        canvas.drawText(text, left + barsWidth, TIMER_Y, timerPaint)
    }

    private fun drawStats(canvas: Canvas, time: Float, centerY: Float) =
        stats.forEachIndexed { index, (value, label) ->
            val progress = Easing.outCubic(Span(STATS_AT + index * 0.12f, 0.5f).at(time))
            val x = STAGE_WIDTH / 2 + (index - 1) * 108f
            val y = centerY + (1 - progress) * 18f

            value.draw(canvas, x, y + 6f, progress)
            label.draw(canvas, x, y + 27f, progress)

            if (index > 0)
                pen.line(
                    canvas,
                    x - 54f,
                    centerY - 16f,
                    x - 54f,
                    centerY + 26f,
                    1.2f,
                    palette.text,
                    0.25f * progress
                )
        }

    private fun drawButton(canvas: Canvas, button: Button, time: Float) {
        val isEnd = button == Button.END
        val refusal = time - refusedAt
        val isRefusing = isEnd && refusal in 0f..REFUSAL_SECONDS
        val shake = if (isRefusing) sin(refusal * 38f) * 9f * exp(-5f * refusal) else 0f
        val alpha = if (isEnd) 0.4f else 1f
        val centerX = centerOf(button)

        canvas.placed(centerX + shake, buttonsY) {
            pen.circle(canvas, 0f, 0f, BUTTON_RADIUS, palette.text, if (isEnd) 0.1f else 0.2f)

            if (isRefusing)
                pen.circle(canvas, 0f, 0f, BUTTON_RADIUS, DECLINE_COLOR, 1 - refusal / REFUSAL_SECONDS)

            buttonIcons.getValue(button).apply {
                this.alpha = Color.alpha(withAlpha(palette.text, if (isRefusing) 1f else alpha))
                draw(canvas)
            }
        }

        buttonLabels.getValue(button).draw(canvas, centerX, buttonsY + BUTTON_RADIUS + 19f, alpha.coerceAtLeast(0.5f))
    }
}
