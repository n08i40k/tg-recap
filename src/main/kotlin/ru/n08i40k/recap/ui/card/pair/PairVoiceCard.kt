package ru.n08i40k.recap.ui.card.pair

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import ru.n08i40k.recap.core.report.PairReport
import ru.n08i40k.recap.core.report.RecapReport
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.CardEnvironment
import ru.n08i40k.recap.ui.card.CardFonts
import ru.n08i40k.recap.ui.card.CardFrame
import ru.n08i40k.recap.ui.card.Easing
import ru.n08i40k.recap.ui.card.HapticBeat
import ru.n08i40k.recap.ui.card.Label
import ru.n08i40k.recap.ui.card.LetterMotions
import ru.n08i40k.recap.ui.card.Span
import ru.n08i40k.recap.ui.card.noise
import ru.n08i40k.recap.ui.card.placed
import ru.n08i40k.recap.ui.card.scatter
import ru.n08i40k.recap.ui.card.springAt
import ru.n08i40k.recap.ui.card.withAlpha

internal class PairVoiceCard private constructor(
    environment: CardEnvironment,
    pair: PairReport
) : PairCard(environment, pair) {
    companion object {
        private const val MIN_SECONDS = 10 * 60
        private const val BARS = 52
        private const val BAR_STEP = 6f

        private const val PLAY_START = 0.4f
        private const val PLAY_SECONDS = 3.7f
        private const val CALLS_AT = 4.2f

        fun create(environment: CardEnvironment, pair: PairReport): PairVoiceCard? {
            val seconds = recordedBy(pair.mine) + recordedBy(pair.theirs) + pair.mine.calls.totalSeconds

            return if (seconds >= MIN_SECONDS)
                PairVoiceCard(environment, pair)
            else
                null
        }

        private fun recordedBy(report: RecapReport): Int =
            report.media.sentVoiceSeconds + report.media.sentRoundSeconds
    }

    private inner class Track(val isMine: Boolean, val seconds: Int, longest: Int, val baseline: Float) {
        val color = if (isMine) colors.mine else colors.theirs
        val avatar = Avatar(isMine, 17f)
        val loudness = if (seconds == 0) 0f else 0.35f + 0.65f * seconds / longest
        val seed = if (isMine) 0 else 50

        val name = Label(
            if (isMine) Strings.pair_you() else peerName,
            18f,
            palette.surfaceText,
            CardFonts.regular,
            maxWidth = 100f
        )

        val durationPaint = fittedPaint(labels.duration(seconds), 44f, 160f, color, Paint.Align.RIGHT)
    }

    override val key = "voice"
    override val palette = environment.palette.plain()

    private val calls = pair.mine.calls
    private val hasCalls = calls.totalSeconds > 0

    private val tracks = run {
        val mine = recordedBy(pair.mine)
        val theirs = recordedBy(pair.theirs)
        val longest = maxOf(mine, theirs, 1)

        listOf(Track(true, mine, longest, 188f), Track(false, theirs, longest, 350f))
    }

    override val images = tracks.map { it.avatar.image }
    override val settledAt = CALLS_AT + 2f

    override val hapticBeats = buildList {
        repeat(12) { add(HapticBeat(PLAY_START + it * PLAY_SECONDS / 12, 0.12f)) }

        if (hasCalls)
            repeat(4) { add(HapticBeat(CALLS_AT + it * 0.16f, 0.5f)) }
    }

    private val title =
        title(Strings.title_pair_voice_lead(), Strings.title_pair_voice_main(), LetterMotions.sounding)

    private val callsPaint = fittedPaint(labels.duration(calls.totalSeconds), 50f, 236f, palette.accent)
    private val callsLabel = Label(
        Strings.card_pair_voice_calls(calls.count),
        18f,
        palette.text,
        CardFonts.regular,
        maxWidth = 236f
    )

    private val longestCall = calls.longest?.let {
        caption(Strings.card_pair_voice_longest(labels.duration(it.seconds)), CALLS_AT + 0.7f, 18f)
    }

    override val description =
        tracks.joinToString { "${if (it.isMine) Strings.pair_you() else peerName}: ${labels.duration(it.seconds)}" }

    private val handset = Path().apply {
        moveTo(-17f, 5f)
        cubicTo(-14f, -9f, 14f, -9f, 17f, 5f)
        lineTo(8f, 8f)
        lineTo(6f, 0f)
        cubicTo(3f, -1.5f, -3f, -1.5f, -6f, 0f)
        lineTo(-8f, 8f)
        close()
    }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time
        val progress = Span(PLAY_START, PLAY_SECONDS).at(time)
        val headX = SIDE + 312f * progress

        tracks.forEach { drawTrack(canvas, it, time, progress, headX) }

        val headAlpha = 1 - Span(PLAY_START + PLAY_SECONDS, 0.3f).at(time)
        pen.line(canvas, headX, 112f, headX, 404f, 2f, palette.text, headAlpha)
        pen.circle(canvas, headX, 112f, 6f, palette.text, headAlpha)

        title.draw(canvas, time)

        if (hasCalls)
            drawCalls(canvas, time - CALLS_AT)

        longestCall?.draw(canvas, time, SIDE, 596f)
    }

    private fun drawTrack(canvas: Canvas, track: Track, time: Float, progress: Float, headX: Float) {
        val isPlaying = progress > 0f && progress < 1f

        pen.box(canvas, 14f, track.baseline - 86f, 332f, 146f, 20f, palette.surface)

        for (bar in 0 until BARS) {
            val x = 26f + bar * BAR_STEP
            val distance = (x - headX) / 20f
            val nearness = if (isPlaying) exp(-distance * distance) else 0f

            val level = (6f + scatter(bar * 3 + track.seed) * 66f *
                    (0.35f + 0.65f * abs(sin(bar * 0.21f + track.seed * 0.028f)))) * track.loudness
            val breath = if (progress >= 1f) 3f * sin(time * 3f - bar * 0.4f) * track.loudness else 0f
            val height = maxOf(3f, level * (1 + nearness * 0.7f * abs(noise(time * 22f + bar))) + breath)

            pen.box(
                canvas,
                x,
                track.baseline + 16f - height / 2,
                4f,
                height,
                2f,
                if (x < headX) track.color else palette.surfaceSecondaryText,
                if (x < headX) 1f else 0.4f
            )
        }

        track.avatar.draw(canvas, 44f, track.baseline - 54f)
        track.name.draw(canvas, 72f, track.baseline - 48f)
        canvas.drawText(
            labels.duration((track.seconds * progress).toInt()),
            332f,
            track.baseline - 40f,
            track.durationPaint
        )
    }

    private fun drawCalls(canvas: Canvas, seconds: Float) {
        if (seconds <= 0f)
            return

        val ringing = if (seconds < 1f) sin(seconds * 40f) * 12f * (1 - seconds) else 0f

        canvas.placed(52f, 494f, ringing, springAt(seconds, 8f, 14f)) {
            pen.circle(canvas, 0f, 0f, 30f, palette.accent)
            canvas.placed(0f, 0f, -135f, 1.05f) { pen.shape(canvas, handset, palette.onAccent) }
        }

        val counted = (calls.totalSeconds * Easing.outCubic((seconds / 0.9f).coerceAtMost(1f))).toInt()

        callsPaint.color = withAlpha(palette.accent, seconds * 5)
        canvas.drawText(labels.duration(counted), 98f, 505f, callsPaint)
        callsLabel.draw(canvas, 98f, 533f, (seconds - 0.2f) * 4)
    }
}
