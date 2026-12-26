package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import ru.n08i40k.recap.core.report.PersonStats
import ru.n08i40k.recap.i18n.Strings
import kotlin.math.sin

internal class NewPeopleCard private constructor(
    environment: CardEnvironment,
    people: List<PersonStats>,
    total: Int
) : RecapCard(environment) {
    companion object {
        private const val MAX_PEOPLE = 4
        private const val MIN_PEOPLE = 2
        private const val MIN_MESSAGES = 10

        private const val ROW_TOP = 108f
        private const val ROW_HEIGHT = 128f
        private const val FIRST_ROW = 0.6f
        private const val ROW_INTERVAL = 0.85f
        private const val TYPING_SECONDS = 0.55f

        private const val BUBBLE_LEFT = 88f
        private const val BUBBLE_HEIGHT = 46f
        private const val BUBBLE_MAX_WIDTH = 252f
        private const val TYPING_WIDTH = 64f

        private fun acquaintances(environment: CardEnvironment): List<PersonStats> =
            environment.report.people.top
                .filter { it.isNew && !it.isNameHidden && it.total >= MIN_MESSAGES }
                .filter { environment.peers.nameOf(it.chatId).isNotEmpty() }

        fun shownIds(people: List<PersonStats>): List<PersonStats> =
            people.filter { it.isNew && !it.isNameHidden && it.total >= MIN_MESSAGES }.take(MAX_PEOPLE)

        fun create(environment: CardEnvironment): NewPeopleCard? {
            val people = acquaintances(environment)

            return people
                .take(MAX_PEOPLE)
                .takeIf { it.size >= MIN_PEOPLE }
                ?.let { NewPeopleCard(environment, it.sortedBy { person -> person.firstMessageDate }, people.size) }
        }
    }

    override val key = "new_people"
    override val palette = environment.palette.plain()
    override val peerIds = people.map { it.chatId }

    private val labels = environment.labels
    private val rows = people.mapIndexed(::Row)

    override val images = rows.map { it.avatar }
    override val settledAt = rows.last().startsAt + 2.2f
    override val hapticBeats = rows.map { HapticBeat(it.startsAt + TYPING_SECONDS, 0.45f) }

    private val title =
        title(Strings.title_new_people_lead(), Strings.title_new_people_main(), LetterMotions.typed)

    private val totalLabel =
        Label("+${labels.number(total)}", 30f, palette.accent, align = Paint.Align.RIGHT)

    override val description =
        "${Strings.title_new_people_lead()} ${Strings.title_new_people_main()}: " +
                people.joinToString { environment.peers.nameOf(it.chatId) }

    private inner class Row(index: Int, person: PersonStats) {
        val startsAt = FIRST_ROW + index * ROW_INTERVAL
        val top = ROW_TOP + index * ROW_HEIGHT
        val avatar = PeerImage(environment, person.chatId, 52f)

        val name = Label(
            environment.peers.nameOf(person.chatId),
            19f,
            palette.accent,
            maxWidth = 160f
        )

        val date = Label(
            labels.dayAndMonth(person.firstMessageDate),
            14f,
            palette.text,
            CardFonts.regular
        )

        val text = Label(
            environment.firstMessages[person.chatId] ?: Strings.card_new_people_first(),
            17f,
            palette.surfaceText,
            CardFonts.regular,
            maxWidth = BUBBLE_MAX_WIDTH - 30f
        )

        val bubble = bubblePath(text.width + 30f)
        val typing = bubblePath(TYPING_WIDTH)

        val since = caption(
            Strings.card_new_people_since(labels.number(person.total)),
            startsAt + TYPING_SECONDS + 0.35f,
            14f
        )
    }

    private fun bubblePath(width: Float) = Path().apply {
        addRoundRect(
            RectF(0f, -BUBBLE_HEIGHT, width, 0f),
            floatArrayOf(18f, 18f, 18f, 18f, 18f, 18f, 5f, 5f),
            Path.Direction.CW
        )
    }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time

        title.draw(canvas, time)
        totalLabel.draw(canvas, STAGE_WIDTH - SIDE, 21f, Span(0.5f, 0.4f).at(time))
        rows.forEach { drawRow(canvas, it, time) }
    }

    private fun drawRow(canvas: Canvas, row: Row, time: Float) {
        val seconds = time - row.startsAt

        if (seconds <= 0f)
            return

        val appearance = Easing.outCubic((seconds / 0.35f).coerceAtMost(1f))
        val isTyping = seconds < TYPING_SECONDS
        val bubbleBottom = row.top + 72f

        row.avatar.draw(canvas, 50f, bubbleBottom - 26f, lerp(0.6f, 1f, appearance), alpha = appearance)
        row.name.draw(canvas, BUBBLE_LEFT, row.top + 18f, appearance)
        row.date.draw(canvas, BUBBLE_LEFT + row.name.width + 10f, row.top + 18f, appearance * 0.8f)

        val scale =
            if (isTyping)
                appearance
            else
                lerp(0.88f, 1f, springAt(seconds - TYPING_SECONDS, 10f, 17f))

        canvas.placed(BUBBLE_LEFT, bubbleBottom, scaleX = scale) {
            pen.shape(canvas, if (isTyping) row.typing else row.bubble, palette.surface)

            if (isTyping)
                for (dot in 0..2) {
                    val jump = sin(time * 9 - dot).coerceAtLeast(0f) * 5f
                    pen.circle(
                        canvas,
                        20f + dot * 12f,
                        -BUBBLE_HEIGHT / 2 - jump,
                        3.7f,
                        palette.surfaceSecondaryText
                    )
                }
            else
                row.text.draw(canvas, 15f, -17f)
        }

        row.since.draw(canvas, time, BUBBLE_LEFT, bubbleBottom + 23f)
    }
}