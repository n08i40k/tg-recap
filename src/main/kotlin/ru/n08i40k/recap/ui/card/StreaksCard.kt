package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.graphics.Paint
import android.text.Layout
import ru.n08i40k.recap.core.report.Streak
import ru.n08i40k.recap.core.report.Streaks
import ru.n08i40k.recap.i18n.Strings
import java.time.LocalDate
import kotlin.math.sin
import kotlin.math.sqrt

internal class StreaksCard private constructor(
    environment: CardEnvironment,
    private val streaks: Streaks
) : RecapCard(environment) {
    companion object {
        const val SHOWN_STREAKS = 5

        private const val MAX_LEVELS = 6
        private const val FALLBACK_EMOJI = "🔥"

        private const val FLAME_X = 180f
        private const val FLAME_Y = 254f
        private const val FLAME_SIZE = 206f
        private const val FLAME_START_SCALE = 0.42f

        private const val AVATAR_SIZE = 76f
        private const val AVATAR_Y = 354f
        private const val AVATAR_OFFSET = 40f

        private const val COUNTER_Y = 430f
        private const val COUNTER_SIZE = 60f
        private const val COUNTER_WIDTH = 270f

        private const val OTHERS_Y = 540f
        private const val OTHER_AVATAR_SIZE = 42f
        private const val OTHER_FLAME_SIZE = 28f
        private const val OTHERS_INTERVAL = 0.22f

        private const val SPARKS = 16

        fun create(environment: CardEnvironment): StreaksCard? =
            environment.report.streaks?.let { StreaksCard(environment, it) }
    }

    private class Stage(val startsAt: Float, val color: Int, val flame: EmojiImage)

    private class Other(
        val avatar: PeerImage,
        val flame: EmojiImage,
        val days: Label,
        val x: Float,
        val appearsAt: Float
    )

    override val key = "streaks"
    override val palette = environment.palette.plain()

    private val labels = environment.labels
    private val colors = environment.palette.sticker
    private val longest = streaks.active.first()
    private val charge = Charge(0.7f, 2.8f)

    private val stages = streaks.levels
        .filter { it.days <= longest.days }
        .takeLast(MAX_LEVELS)
        .mapIndexed { index, level ->
            Stage(
                if (index == 0) 0f else timeOf(level.days),
                level.color ?: palette.accent,
                EmojiImage(environment, RowIcon.CustomEmoji(level.emojiId), FLAME_SIZE, palette.accent)
            )
        }

    private val fallbackFlame = EmojiImage(environment, RowIcon.Emoji(FALLBACK_EMOJI), FLAME_SIZE, palette.text)
    private val self = PeerImage(environment, null, AVATAR_SIZE)
    private val partner = PeerImage(environment, longest.chatId, AVATAR_SIZE)

    private val othersAt = charge.end + 0.9f
    private val others = arrangeOthers()
    private val notesAt = othersAt + others.size * OTHERS_INTERVAL + 0.3f

    override val settledAt = notesAt + 1.2f

    override val hapticBeats =
        charge.beats +
                stages.drop(1).map { HapticBeat(it.startsAt, 0.9f, isBurst = true) } +
                others.map { HapticBeat(it.appearsAt, 0.4f) }

    override val images: List<CardImage> =
        stages.map { it.flame } + fallbackFlame + self + partner + others.flatMap { listOf(it.avatar, it.flame) }

    private val title =
        title(Strings.title_streaks_lead(), Strings.title_streaks_main(), LetterMotions.knockedBy(charge))

    private val counterSize = run {
        val width = textPaint(COUNTER_SIZE, 0, CardFonts.display).measureText(daysText(longest.days))

        COUNTER_SIZE * (COUNTER_WIDTH / width).coerceAtMost(1f)
    }

    private var counterValue = 1
    private var counter = counterOf(counterValue)

    private val partnerNote = caption(
        Strings.card_streaks_partner(startOf(longest.firstDay), environment.peers.shortNameOf(longest.chatId)),
        charge.end + 0.4f,
        17f,
        alignment = Layout.Alignment.ALIGN_CENTER
    )

    private val factText = environment.phrasing.pick("streaks.fact", facts())

    private val fact = caption(
        factText,
        notesAt,
        16f,
        alignment = Layout.Alignment.ALIGN_CENTER
    )

    override val peerIds = streaks.active.take(SHOWN_STREAKS).map { it.chatId }

    override val description =
        "${Strings.title_streaks_lead()} ${Strings.title_streaks_main()}: ${daysText(longest.days)}. " +
                factText.replace("*", "")

    private fun daysText(days: Int): String =
        Strings.card_streaks_days(days, labels.number(days))

    private fun counterOf(days: Int) =
        Sticker(listOf(daysText(days)), counterSize, colors.vivid, colors.die)

    private fun startOf(day: LocalDate): String =
        if (day.year == environment.report.period.endExclusive.minusDays(1).year)
            labels.dayAndMonth(day)
        else
            labels.fullDate(day)

    private fun timeOf(days: Int): Float =
        charge.start + charge.duration * sqrt(days / longest.days.toFloat())

    private fun facts(): List<String> = buildList {
        add(Strings.card_streaks_active(streaks.active.size, labels.number(streaks.active.size)))

        val restored = streaks.restoredDays

        if (restored > 0)
            add(Strings.card_streaks_restored(restored, labels.number(restored)))

        streaks.bestPetPoints
            ?.takeIf { it > 0 }
            ?.let { add(Strings.card_streaks_pet(it, labels.number(it))) }
    }

    private fun arrangeOthers(): List<Other> {
        val shown = streaks.active.drop(1).take(SHOWN_STREAKS - 1)
        val step = (STAGE_WIDTH - SIDE * 2) / shown.size.coerceAtLeast(1)

        return shown.mapIndexed { index, streak ->
            Other(
                PeerImage(environment, streak.chatId, OTHER_AVATAR_SIZE),
                EmojiImage(environment, iconOf(streak), OTHER_FLAME_SIZE, palette.accent),
                Label(labels.number(streak.days), 20f, palette.text, align = Paint.Align.CENTER),
                SIDE + step * (index + 0.5f),
                othersAt + index * OTHERS_INTERVAL
            )
        }
    }

    private fun iconOf(streak: Streak): RowIcon =
        streaks.levelOf(streak.days)
            ?.let { RowIcon.CustomEmoji(it.emojiId) }
            ?: RowIcon.Emoji(FALLBACK_EMOJI)

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time
        val stage = stages.lastOrNull { it.startsAt <= time }

        title.draw(canvas, time)

        for (reached in stages.drop(1))
            drawShockwave(canvas, time - reached.startsAt, reached.color)

        drawShockwave(canvas, time - charge.end, stage?.color ?: palette.accent)
        drawSparks(canvas, time, stage?.color ?: palette.accent)
        drawFlame(canvas, time, stage, frame.tilt)
        drawAvatars(canvas, time)
        drawCounter(canvas, time, frame.tilt)

        partnerNote.draw(canvas, time, SIDE, 494f)

        for (other in others)
            drawOther(canvas, other, time)

        fact.draw(canvas, time, SIDE, if (others.isEmpty()) 540f else 624f)
    }

    private fun drawShockwave(canvas: Canvas, seconds: Float, color: Int) =
        pen.shockwave(canvas, FLAME_X, FLAME_Y, 190f, Span(0f, 0.7f).at(seconds), color)

    private fun drawFlame(canvas: Canvas, time: Float, stage: Stage?, tilt: Float) {
        val progress = charge.progressAt(time)
        val isCharged = time >= charge.end
        val appearance = springAt(time - 0.2f, 9f, 14f)

        val growth =
            if (isCharged)
                lerp(0.86f, 1f, springAt(time - charge.end))
            else
                lerp(FLAME_START_SCALE, 0.86f, Easing.smooth(progress)) * (1 + charge.kickAt(time))

        val change = stage
            ?.takeIf { it.startsAt > 0f }
            ?.let { 1 + 0.16f * (1 - springAt(time - it.startsAt + 1e-4f, 8f, 18f)) }
            ?: 1f

        val image = stage?.flame?.takeIf { it.isReady } ?: fallbackFlame
        val scale = growth * change * appearance

        image.draw(
            canvas,
            FLAME_X,
            FLAME_Y + FLAME_SIZE / 2 * (1 - scale),
            scale,
            tilt * 2f
        )
    }

    private fun drawSparks(canvas: Canvas, time: Float, color: Int) {
        val strength = charge.progressAt(time)

        if (strength <= 0f)
            return

        for (index in 0 until SPARKS) {
            val lifetime = 1.3f + scatter(index) * 1.1f
            val age = (time / lifetime + scatter(index + 50)) % 1f
            val side = (scatter(index + 100) - 0.5f) * 190f

            pen.circle(
                canvas,
                FLAME_X + side * (0.55f + age * 0.45f) + sin(time * 3 + index) * 5f,
                FLAME_Y + 70f - age * 190f,
                (1.6f + scatter(index + 150) * 2.6f) * (1 - age * 0.6f),
                color,
                strength * sin(age * Math.PI.toFloat())
            )
        }
    }

    private fun drawAvatars(canvas: Canvas, time: Float) {
        val meeting = springAt(time - 0.1f, 8f, 13f)

        drawAvatar(canvas, self, FLAME_X - lerp(230f, AVATAR_OFFSET, meeting), AVATAR_Y, AVATAR_SIZE)
        drawAvatar(canvas, partner, FLAME_X + lerp(230f, AVATAR_OFFSET, meeting), AVATAR_Y, AVATAR_SIZE)
    }

    private fun drawAvatar(canvas: Canvas, image: PeerImage, x: Float, y: Float, size: Float, scale: Float = 1f) {
        pen.circle(canvas, x, y, (size / 2 + size * 0.055f) * scale, palette.gradient.first())
        image.draw(canvas, x, y, scale)
    }

    private fun drawCounter(canvas: Canvas, time: Float, tilt: Float) {
        val progress = charge.progressAt(time)

        if (progress <= 0f)
            return

        val value = (longest.days * progress * progress).toInt().coerceAtLeast(1)

        if (value != counterValue) {
            counterValue = value
            counter = counterOf(value)
        }

        val scale =
            if (time >= charge.end)
                lerp(0.86f, 1f, springAt(time - charge.end))
            else
                lerp(0.5f, 0.86f, Easing.smooth(progress)) * (1 + charge.kickAt(time))

        counter.draw(canvas, FLAME_X, COUNTER_Y, -4f * progress + tilt * 1.5f, scale)
    }

    private fun drawOther(canvas: Canvas, other: Other, time: Float) {
        val scale = springAt(time - other.appearsAt, 9f, 16f)

        if (scale <= 0f)
            return

        drawAvatar(canvas, other.avatar, other.x, OTHERS_Y, OTHER_AVATAR_SIZE, scale)
        other.flame.draw(canvas, other.x + 18f, OTHERS_Y - 17f, scale)
        other.days.draw(canvas, other.x, OTHERS_Y + 45f, (time - other.appearsAt) * 4)
    }
}