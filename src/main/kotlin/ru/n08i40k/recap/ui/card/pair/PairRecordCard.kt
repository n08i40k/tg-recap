package ru.n08i40k.recap.ui.card.pair

import android.graphics.Canvas
import java.time.Instant
import java.time.ZoneId
import kotlin.math.exp
import kotlin.math.roundToInt
import ru.n08i40k.recap.core.report.Conversation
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
import ru.n08i40k.recap.ui.card.placed
import ru.n08i40k.recap.ui.card.textPaint

internal class PairRecordCard private constructor(
    environment: CardEnvironment,
    pair: PairReport,
    private val conversation: Conversation
) : PairCard(environment, pair) {
    companion object {
        private const val MIN_MESSAGES = 50
        private const val MIN_SECONDS = 30 * 60
        private const val DAY_MINUTES = 24 * 60

        private const val TALK_START = 0.5f
        private const val TALK_SECONDS = 4f
        private const val FINALE = TALK_START + TALK_SECONDS

        fun create(environment: CardEnvironment, pair: PairReport): PairRecordCard? =
            pair.person.longestConversation
                ?.takeIf { it.messages >= MIN_MESSAGES && it.endDate - it.startDate >= MIN_SECONDS }
                ?.let { PairRecordCard(environment, pair, it) }
    }

    override val key = "record"
    override val palette = environment.palette.plate(NightCity.NIGHT, WHITE)

    override val settledAt = FINALE + 1.5f
    override val hapticBeats =
        (0 until 9).map { HapticBeat(TALK_START + it * 0.44f, 0.15f) } + HapticBeat(FINALE, 0.9f)

    private val start = Instant.ofEpochSecond(conversation.startDate.toLong()).atZone(ZoneId.systemDefault())
    private val startMinute = start.hour * 60 + start.minute
    private val minutes = (conversation.endDate - conversation.startDate) / 60

    private val city = NightCity(colors.mine, colors.theirs, pen)

    private val title =
        title(Strings.title_pair_record_lead(), Strings.title_pair_record_main(), LetterMotions.typed)

    private val clockPaint = textPaint(96f, WHITE, CardFonts.condensed)
    private val countPaint = fittedPaint(labels.number(conversation.messages), 80f, 150f, WHITE)
    private val countWidth = countPaint.measureText(labels.number(conversation.messages))

    private val countLabel = Label(
        Strings.card_pair_record_messages(conversation.messages),
        18f,
        WHITE,
        CardFonts.regular,
        maxWidth = STAGE_WIDTH - SIDE * 2 - countWidth - 14f
    )

    private val length = labels.duration(conversation.endDate - conversation.startDate)
    private val durationLabel = Label(
        length,
        18f,
        WHITE,
        CardFonts.regular,
        maxWidth = STAGE_WIDTH - SIDE * 2 - countWidth - 14f
    )

    private val note = caption(
        period(),
        FINALE + 0.1f
    )

    override val description =
        "${Strings.title_pair_record_lead()} ${Strings.title_pair_record_main()}: " +
                Strings.pair_messages(conversation.messages, labels.number(conversation.messages)) +
                ", $length"

    private fun period(): String {
        val from = clockOf(startMinute)
        val to = clockOf(startMinute + minutes)

        if (startMinute + minutes < DAY_MINUTES)
            return Strings.card_pair_record_when(labels.dayAndMonth(conversation.startDate), from, to)

        return Strings.card_pair_record_when_days(
            labels.date(conversation.endDate),
            to,
            labels.date(conversation.startDate),
            from
        )
    }

    private fun clockOf(minute: Int): String {
        val shown = minute % DAY_MINUTES

        return "%02d:%02d".format(shown / 60, shown % 60)
    }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time
        val progress = Easing.inOut(Span(TALK_START, TALK_SECONDS).at(time))
        val minute = startMinute + (minutes * progress).toInt()

        city.draw(canvas, frame, (startMinute + minutes * progress) / 60f % 24f, isTalking = time < FINALE)

        title.draw(canvas, time)
        canvas.drawText(clockOf(minute), SIDE, 170f, clockPaint)

        val scale = if (time > FINALE) 1 + 0.14f * exp(-6f * (time - FINALE)) else 1f

        canvas.placed(SIDE, 574f, scaleX = scale) {
            canvas.drawText(labels.number((conversation.messages * progress).roundToInt()), 0f, 0f, countPaint)
        }

        countLabel.draw(canvas, SIDE + countWidth + 14f, 548f, Span(0.6f, 0.3f).at(time))
        durationLabel.draw(canvas, SIDE + countWidth + 14f, 571f, Span(0.8f, 0.3f).at(time))
        note.draw(canvas, time, SIDE, 616f)
    }
}