package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.graphics.Paint
import ru.n08i40k.recap.core.report.PersonStats
import ru.n08i40k.recap.i18n.Strings
import kotlin.math.ceil
import kotlin.math.roundToInt

internal class PeopleCard private constructor(
    environment: CardEnvironment,
    people: List<PersonStats>
) : RecapCard(environment) {
    companion object {
        private const val MAX_PEOPLE = 5
        private const val MIN_PEOPLE = 2

        private const val BASE_Y = 556f
        private const val COLUMN_WIDTH = 64f
        private const val BUBBLE_STEP = 12f
        private const val BUBBLE_HEIGHT = 9.6f
        private const val MAX_BUBBLES = 27

        private const val GROWTH_START = 0.4f
        private const val GROWTH_SECONDS = 3.6f

        fun create(environment: CardEnvironment): PeopleCard? =
            environment.report.people.top
                .filterNot { it.isNameHidden || environment.peers.nameOf(it.chatId).isEmpty() }
                .take(MAX_PEOPLE)
                .takeIf { it.size >= MIN_PEOPLE }
                ?.let { PeopleCard(environment, it) }
    }

    override val key = "people"
    override val palette = environment.palette.plain()
    override val peerIds = people.map { it.chatId }

    private val growthEnd = GROWTH_START + GROWTH_SECONDS

    override val settledAt = growthEnd + 1.4f
    override val hapticBeats =
        (1..12).map { HapticBeat(GROWTH_START + GROWTH_SECONDS * it / 13, 0.12f + it * 0.02f) } +
                HapticBeat(growthEnd + 0.15f, 0.9f)

    private val labels = environment.labels
    private val months = people.flatMap { it.totalByMonth.keys }.distinct().sorted()
    private val maxTotal = people.maxOf { it.total }

    private val towers = people.mapIndexed { rank, person ->
        val offset = if (rank % 2 == 1) (rank + 1) / 2 else -rank / 2

        Tower(
            person,
            rank,
            STAGE_WIDTH / 2 + offset * COLUMN_WIDTH - (people.size + 1) % 2 * COLUMN_WIDTH / 2
        )
    }

    override val images = towers.map { it.avatar }

    private val title =
        title(Strings.title_people_lead(), Strings.title_people_main(), LetterMotions.stacked)

    private val legend = run {
        val shown = people.sumOf { it.total }.toDouble()
        val everyone = environment.report.people.top.sumOf { it.total }
        val conversations = people.sumOf { it.conversations }

        val phrases = listOfNotNull(
            Strings.card_people_legend(labels.percent(people.sumOf { it.sent } / shown)),
            Strings.card_people_part(labels.percent(shown / everyone)),
            conversations.takeIf { it > 0 }?.let {
                Strings.card_people_starts(labels.percent(people.sumOf { it.startedByMe } / it.toDouble()))
            }
        )

        caption(environment.phrasing.pick("people.legend", phrases), growthEnd + 0.4f, 16f)
    }

    override val description =
        "${Strings.title_people_lead()} ${Strings.title_people_main()}: " +
                people.joinToString { "${environment.peers.nameOf(it.chatId)}, ${labels.number(it.total)}" }

    private inner class Tower(val person: PersonStats, val rank: Int, val centerX: Float) {
        val avatar = PeerImage(environment, person.chatId, if (rank == 0) 60f else 50f)

        val name = Label(
            environment.peers.shortNameOf(person.chatId),
            16f,
            if (rank == 0) palette.accent else palette.text,
            align = Paint.Align.CENTER,
            maxWidth = COLUMN_WIDTH - 5f
        )

        private val countPaint = textPaint(15f, palette.text, CardFonts.regular)
            .apply { textAlign = Paint.Align.CENTER }

        private val mineShare = person.sent / person.total.toFloat()

        private val totals = months.runningFold(0) { total, month ->
            total + (person.totalByMonth[month] ?: 0)
        }

        fun totalAt(progress: Float): Float {
            val position = progress * months.size
            val step = position.toInt().coerceAtMost(months.lastIndex)

            return lerp(totals[step].toFloat(), totals[step + 1].toFloat(), position - step)
        }

        fun isMine(index: Int): Boolean =
            scatter(rank * 70 + index) < mineShare

        fun drawCount(canvas: Canvas, value: Float) =
            canvas.drawText(labels.number(value.roundToInt()), centerX, BASE_Y + 42f, countPaint)
    }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time
        val progress = Span(GROWTH_START, GROWTH_SECONDS).at(time)
            .let { lerp(it, Easing.smooth(it), 0.6f) }

        title.draw(canvas, time)
        pen.line(canvas, 18f, BASE_Y + 3f, STAGE_WIDTH - 18f, BASE_Y + 3f, 3f, palette.surfaceHighlight)

        towers.forEach { drawTower(canvas, it, progress, time, frame.tilt) }
        legend.draw(canvas, time, SIDE, 628f)
    }

    private fun drawTower(canvas: Canvas, tower: Tower, progress: Float, time: Float, tilt: Float) {
        val total = tower.totalAt(progress)
        val height = (total / maxTotal * MAX_BUBBLES).coerceAtLeast(0.6f)
        val sway = if (time < growthEnd) noise(time * 7 + tower.rank * 4) else 0f

        for (index in 0 until ceil(height).toInt()) {
            val growth = (height - index).coerceAtMost(1f)
            val isMine = tower.isMine(index)
            val width = 24f + scatter(tower.rank * 33 + index) * 28f
            val lean = (sway * 0.05f + tilt * 0.12f) * index
            val edge = tower.centerX + if (isMine) 28f - width else -28f

            pen.box(
                canvas,
                edge + lean,
                BASE_Y - (index + 1) * BUBBLE_STEP + 2f - (1 - growth) * 8f,
                width,
                BUBBLE_HEIGHT,
                4.6f,
                if (isMine) palette.accent else palette.outBubble,
                growth
            )
        }

        val landing =
            if (tower.rank == 0 && time > growthEnd)
                lerp(1.16f, 1f, springAt(time - growthEnd, 7f, 15f))
            else
                1f

        val radius = if (tower.rank == 0) 30f else 25f
        val top = BASE_Y - height * BUBBLE_STEP - radius - 7f
        val headX = tower.centerX + (sway * 0.05f + tilt * 0.12f) * height

        pen.circle(canvas, headX, top, (radius + 3f) * landing, palette.gradient.first())

        if (tower.rank == 0 && time > growthEnd) {
            pen.shockwave(canvas, headX, top, 90f, (time - growthEnd) / 0.7f, palette.accent)
            pen.ring(canvas, headX, top, (radius + 3f) * landing, 3f, palette.accent)
        }

        tower.avatar.draw(canvas, headX, top, landing, sway * 4f)
        tower.name.draw(canvas, tower.centerX, BASE_Y + 23f)
        tower.drawCount(canvas, total)
    }
}