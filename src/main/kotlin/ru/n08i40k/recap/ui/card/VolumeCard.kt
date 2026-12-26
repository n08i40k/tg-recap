package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.graphics.Paint
import ru.n08i40k.recap.i18n.Strings

internal class VolumeCard(environment: CardEnvironment) : RecapCard(environment) {
    private companion object {
        const val NUMBER_CENTER_Y = 272f
        const val NUMBER_WIDTH = 272f
        const val NUMBER_MAX_SIZE = 178f
        const val NUMBER_MAX_HEIGHT = 290f
        const val NUMBER_ROTATION = -6f

        const val START_SCALE = 0.3f
        const val CHARGED_SCALE = 0.86f
        const val TREMBLE = 3.2f

        const val STATS_BASELINE = 560f
        const val FACT_BASELINE = 622f

        const val PAGE_CHARS = 1800
        const val TYPED_WORDS_PER_MINUTE = 40
        const val SPOKEN_WORDS_PER_MINUTE = 150
        const val HOUR_SECONDS = 3600
        const val DAY_SECONDS = 86_400
    }

    private val volume = environment.report.volume
    private val labels = environment.labels
    private val colors = environment.palette.sticker

    override val key = "volume"
    override val palette = environment.palette.plain()

    private val charge = Charge(0.5f, 2.5f)
    private val averageSlap = Slap(charge.end + 0.55f)
    private val statsAt = averageSlap.landsAt + 0.2f

    override val settledAt = statsAt + 1.8f
    override val hapticBeats =
        charge.beats + listOfNotNull(HapticBeat(averageSlap.landsAt, 0.5f).takeIf { volume.sentPerDay >= 1 })

    private val title =
        title(Strings.title_volume_lead(), Strings.title_volume_main(), LetterMotions.knockedBy(charge))

    private val received = stat(volume.received, Strings.card_volume_received(), statsAt, size = 42f)

    private val words = stat(
        volume.sentWords.toInt(),
        Strings.card_volume_words(),
        statsAt + 0.15f,
        size = 42f,
        align = Paint.Align.RIGHT
    )

    private val factText = environment.phrasing.pick("volume.fact", facts())
    private val fact = caption(factText, statsAt + 0.6f, 15f)

    private val finalLines = linesOf(volume.sent)

    private val numberSize = run {
        val widest = finalLines.maxOf { textPaint(100f, 0, CardFonts.display).measureText(it) }
        val byHeight = NUMBER_MAX_HEIGHT / finalLines.size

        minOf(NUMBER_MAX_SIZE, byHeight, NUMBER_WIDTH / widest * 100f)
    }

    private val averageText = volume.sentPerDay
        .takeIf { it >= 1 }
        ?.let { Strings.card_volume_average(labels.number(it)) }

    private val average = averageText?.let { Sticker(listOf(it), 34f, colors.deep, colors.die) }

    private var numberValue = -1
    private var number = Sticker(listOf("0"), numberSize, colors.vivid, colors.die)

    override val description =
        listOfNotNull(
            Strings.title_volume_lead(),
            labels.number(volume.sent),
            averageText,
            "${Strings.card_volume_received()} ${labels.number(volume.received)}",
            factText.replace("*", "")
        ).joinToString(". ")

    private fun linesOf(value: Int): List<String> =
        labels.number(value).split(' ')

    private fun facts(): List<String> = buildList {
        val pages = (volume.sentChars / PAGE_CHARS).toInt()

        if (pages > 1)
            add(Strings.card_volume_pages(pages, labels.number(pages)))

        val typingSeconds = (volume.sentWords * 60 / TYPED_WORDS_PER_MINUTE).toInt()
        val speakingSeconds = (volume.sentWords * 60 / SPOKEN_WORDS_PER_MINUTE).toInt()

        if (typingSeconds >= HOUR_SECONDS)
            add(Strings.card_volume_typing(hours(typingSeconds)))

        if (speakingSeconds >= HOUR_SECONDS)
            add(Strings.card_volume_aloud(hours(speakingSeconds)))

        val days = environment.report.completeness.elapsedDays
        val interval = (days.toLong() * DAY_SECONDS / volume.sent).toInt()

        if (interval < DAY_SECONDS)
            add(Strings.card_volume_interval(labels.duration(interval)))

        if (volume.received > 0)
            add(Strings.card_volume_ratio(labels.number(volume.sent * 100L / volume.received)))

        add(Strings.card_volume_length(labels.number(volume.sentChars / volume.sent)))
    }

    private fun hours(seconds: Int): String =
        Strings.duration_brief_hours(labels.number(seconds / HOUR_SECONDS))

    private fun numberAt(progress: Float): Sticker {
        val value = (volume.sent * progress * progress).toInt()

        if (value != numberValue) {
            numberValue = value
            number = Sticker(linesOf(value), numberSize, colors.vivid, colors.die)
        }

        return number
    }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time

        title.draw(canvas, time)

        pen.shockwave(
            canvas,
            STAGE_WIDTH / 2,
            NUMBER_CENTER_Y,
            260f,
            Span(charge.end, 0.7f).at(time),
            palette.accent
        )

        drawNumber(canvas, time, frame.tilt)

        if (average != null && averageSlap.isVisible(time))
            average.draw(
                canvas,
                STAGE_WIDTH - SIDE - average.width / 2 - 8f,
                NUMBER_CENTER_Y + NUMBER_MAX_HEIGHT / 2 + 30f,
                5f + frame.tilt * 2f,
                averageSlap.scaleAt(time),
                averageSlap.liftAt(time)
            )

        received.draw(canvas, time, SIDE, STATS_BASELINE)
        words.draw(canvas, time, STAGE_WIDTH - SIDE, STATS_BASELINE)
        fact.draw(canvas, time, SIDE, FACT_BASELINE)
    }

    private fun drawNumber(canvas: Canvas, time: Float, tilt: Float) {
        val progress = charge.progressAt(time)

        if (progress <= 0f)
            return

        val sticker = numberAt(progress)
        val isCharged = time >= charge.end

        val scale =
            if (isCharged)
                lerp(CHARGED_SCALE, 1f, springAt(time - charge.end))
            else
                lerp(START_SCALE, CHARGED_SCALE, Easing.smooth(progress)) * (1 + charge.kickAt(time))

        val tremble =
            if (isCharged)
                0f
            else
                TREMBLE * progress * progress

        val hasLanded = average != null && time >= averageSlap.landsAt
        val nudge = 1 - springAt(time - averageSlap.landsAt + 1e-4f, 12f, 26f)
        val push = if (hasLanded) nudge * 2.5f else 0f

        sticker.draw(
            canvas,
            STAGE_WIDTH / 2 + tremble * noise(time * 47f + 5f),
            NUMBER_CENTER_Y + tremble * noise(time * 52f + 13f) - push,
            lerp(0f, NUMBER_ROTATION, progress) + tremble * noise(time * 39f) + tilt * 1.5f,
            scale,
            lift = if (isCharged) 0f else 0.35f * progress
        )
    }
}