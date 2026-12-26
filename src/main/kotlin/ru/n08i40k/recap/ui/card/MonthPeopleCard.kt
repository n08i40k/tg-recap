package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.graphics.Paint
import ru.n08i40k.recap.core.palette.CardTone
import ru.n08i40k.recap.i18n.Strings
import kotlin.math.cos
import kotlin.math.exp

internal class MonthPeopleCard private constructor(
    environment: CardEnvironment,
    winners: List<Pair<Int, Long>>
) : RecapCard(environment) {
    companion object {
        private const val MAX_MONTHS = 12
        private const val MIN_MONTHS = 4
        private const val NOTE_SIZE = 17f
        private const val NOTE_NAME_WIDTH = 175f

        private const val WALL_TOP = 96f
        private const val COLUMN_WIDTH = 112f
        private const val ROW_HEIGHT = 126f
        private const val FIRST_FRAME = 0.4f
        private const val FRAME_INTERVAL = 0.22f

        private const val PAPER = 0xFFFBF5F8.toInt()
        private const val INK = 0xFF2A1621.toInt()
        private const val WOOD = 0xFF8A5A3C.toInt()
        private const val GOLD = 0xFFD9A94E.toInt()

        fun create(environment: CardEnvironment): MonthPeopleCard? =
            environment.report.people.bestByMonth
                .filterValues { environment.peers.nameOf(it).isNotEmpty() }
                .toList()
                .sortedBy { it.first }
                .takeLast(MAX_MONTHS)
                .takeIf { it.size >= MIN_MONTHS }
                ?.let { MonthPeopleCard(environment, it) }
    }

    override val key = "month_people"
    override val palette = environment.palette.solid(CardTone.DEEP)
    override val peerIds = winners.map { it.second }.distinct()

    private val champion = winners.groupingBy { it.second }.eachCount().maxBy { it.value }.key
    private val lastFrameAt = FIRST_FRAME + winners.lastIndex * FRAME_INTERVAL

    override val settledAt = lastFrameAt + 2.4f
    override val hapticBeats =
        winners.indices.map { HapticBeat(FIRST_FRAME + it * FRAME_INTERVAL, 0.3f) }

    private val labels = environment.labels
    private val title =
        title(Strings.title_month_people_lead(), Strings.title_month_people_main(), LetterMotions.hung)

    private val frames = winners.mapIndexed { index, (month, chatId) -> Frame(index, month, chatId) }

    override val images = frames.map { it.photo }

    private val note = run {
        val name = Caption.fitName(environment.peers.nameOf(champion), NOTE_SIZE, NOTE_NAME_WIDTH)
        val wins = winners.count { it.second == champion }

        val phrases = listOfNotNull(
            Strings.card_month_people_champion(wins, name),
            Strings.card_month_people_champion_part(wins, name, winners.size).takeIf { wins > 1 }
        )

        caption(environment.phrasing.pick("month_people.note", phrases), lastFrameAt + 0.7f, NOTE_SIZE)
    }

    override val description =
        winners.joinToString { (month, chatId) ->
            "${labels.monthName(month)}: ${environment.peers.nameOf(chatId)}"
        }

    private inner class Frame(val index: Int, month: Int, chatId: Long) {
        val photo = PeerImage(environment, chatId, 72f, isRound = false)
        val isGold = chatId == champion
        val hungAt = FIRST_FRAME + index * FRAME_INTERVAL
        val centerX = STAGE_WIDTH / 2 + (index % 3 - 1) * COLUMN_WIDTH
        val top = WALL_TOP + index / 3 * ROW_HEIGHT

        val month =
            Label(labels.brieflyMonth(month), 12f, INK, CardFonts.regular, Paint.Align.CENTER)

        val name = Label(
            environment.peers.shortNameOf(chatId),
            14f,
            INK,
            align = Paint.Align.CENTER,
            maxWidth = 76f
        )
    }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        title.draw(canvas, frame.time)
        frames.forEach { drawFrame(canvas, it, frame.time - it.hungAt, frame.tilt) }
        note.draw(canvas, frame.time, SIDE, 626f)
    }

    private fun drawFrame(canvas: Canvas, frame: Frame, seconds: Float, tilt: Float) {
        if (seconds <= 0f)
            return

        val side = if (frame.index % 2 == 0) 1f else -1f
        val swing = 19f * exp(-1.7f * seconds) * cos(7 * seconds) * side + tilt * 5f
        val drop = (1 - Easing.outCubic((seconds / 0.25f).coerceAtMost(1f))) * -26f

        canvas.placed(frame.centerX, frame.top + drop, swing) {
            pen.line(canvas, 0f, 0f, -20f, 15f, 1.2f, palette.text, 0.5f)
            pen.line(canvas, 0f, 0f, 20f, 15f, 1.2f, palette.text, 0.5f)
            pen.box(canvas, -45f, 18f, 92f, 105f, 4f, 0xFF000000.toInt(), 0.28f)
            pen.box(canvas, -46f, 14f, 92f, 104f, 4f, if (frame.isGold) GOLD else WOOD)
            pen.box(canvas, -46f, 14f, 92f, 2f, 1f, 0xFFFFFFFF.toInt(), 0.35f)
            pen.box(canvas, -40f, 20f, 80f, 92f, 1.5f, PAPER)
            frame.photo.draw(canvas, 0f, 60f, alpha = seconds * 6)
            pen.box(canvas, -40f, 82f, 80f, 30f, 1.5f, PAPER)
            frame.name.draw(canvas, 0f, 96f)
            frame.month.draw(canvas, 0f, 108f, 0.75f)
        }

        pen.circle(canvas, frame.centerX, frame.top + drop, 2.8f, palette.text)
    }
}