package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.graphics.Paint
import ru.n08i40k.recap.core.report.PersonStats
import ru.n08i40k.recap.i18n.Strings
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

internal class FadedChatsCard private constructor(
    environment: CardEnvironment,
    people: List<PersonStats>
) : RecapCard(environment) {
    companion object {
        private const val MAX_PEOPLE = 4
        private const val MIN_PEOPLE = 2

        private const val ROW_TOP = 160f
        private const val ROW_HEIGHT = 118f
        private const val WAVE_LEFT = 92f
        private const val BARS = 46
        private const val BAR_STEP = 5.4f
        private const val BAR_WIDTH = 3.5f

        private const val PLAY_START = 0.4f
        private const val PLAY_SECONDS = 3.2f

        fun create(environment: CardEnvironment): FadedChatsCard? =
            environment.report.people.top
                .filter { it.isFaded && !it.isNameHidden }
                .filter { environment.peers.nameOf(it.chatId).isNotEmpty() }
                .take(MAX_PEOPLE)
                .takeIf { it.size >= MIN_PEOPLE }
                ?.let { FadedChatsCard(environment, it) }
    }

    override val key = "faded"
    override val palette = environment.palette.plain()
    override val peerIds = people.map { it.chatId }
    override val settledAt = PLAY_START + PLAY_SECONDS + 1.6f

    private val labels = environment.labels
    private val periodStart = environment.report.period.start
    private val rows = people.mapIndexed(::Row)

    override val images = rows.map { it.avatar }

    private val title =
        title(Strings.title_faded_lead(), Strings.title_faded_main(), LetterMotions.dozing)

    private val sleepPaint = textPaint(17f, palette.accent, CardFonts.condensed)
        .apply { textAlign = Paint.Align.CENTER }

    override val description =
        "${Strings.title_faded_lead()} ${Strings.title_faded_main()}: " +
                people.joinToString { environment.peers.nameOf(it.chatId) }

    private inner class Row(val index: Int, person: PersonStats) {
        val avatar = PeerImage(environment, person.chatId, 58f)
        val centerY = ROW_TOP + index * ROW_HEIGHT
        val name = Label(environment.peers.nameOf(person.chatId), 18f, palette.text, maxWidth = 142f)

        val last = Label(
            Strings.card_faded_last(labels.dayAndMonth(person.lastMessageDate)),
            14.5f,
            palette.secondaryText,
            CardFonts.regular,
            Paint.Align.RIGHT,
            maxWidth = 106f
        )

        val bars = volumesOf(person)
        val lastLoudBar = bars.indexOfLast { it > 0f }
        val sleepsAt = PLAY_START + PLAY_SECONDS * (lastLoudBar + 1f) / BARS
    }

    private fun volumesOf(person: PersonStats): List<Float> {
        val firstMonth = periodStart.year * 12 + periodStart.monthValue - 1
        val monthCount = maxOf(
            1,
            (person.totalByMonth.keys.maxOrNull() ?: firstMonth) - firstMonth + 1,
            12
        )
        val loudest = person.totalByMonth.values.max().toFloat()

        return List(BARS) { bar ->
            val position = (bar + 0.5f) / BARS * monthCount - 0.5f
            val before = person.totalByMonth[firstMonth + position.toInt()] ?: 0
            val after = person.totalByMonth[firstMonth + position.toInt() + 1] ?: 0
            val volume = lerp(before.toFloat(), after.toFloat(), position - position.toInt()) / loudest

            if (volume < 0.004f)
                0f
            else
                sqrt(volume.coerceAtLeast(0f)) * (0.35f + 0.65f * abs(noise(bar * 2.3f + person.chatId % 100)))
        }
    }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        title.draw(canvas, frame.time)
        rows.forEach { drawRow(canvas, it, frame.time) }
    }

    private fun drawRow(canvas: Canvas, row: Row, time: Float) {
        val appearance = Easing.outCubic(Span(0.1f + row.index * 0.1f, 0.4f).at(time))
        val played = Easing.inOut(Span(PLAY_START, PLAY_SECONDS).at(time)) * BARS

        row.bars.forEachIndexed { bar, volume ->
            if (bar > played)
                return@forEachIndexed

            val breath = 3.4f + 1.5f * sin(time * 1.6f - bar * 0.16f + row.index)
            val height = maxOf(breath, volume * 66f)
            val isLoud = volume * 66f > breath

            pen.box(
                canvas,
                WAVE_LEFT + bar * BAR_STEP,
                row.centerY - height / 2,
                BAR_WIDTH,
                height,
                BAR_WIDTH / 2,
                if (isLoud) palette.accent else palette.text,
                if (isLoud) 1f else 0.28f
            )
        }

        val asleep = Easing.smooth(Span(row.sleepsAt, 0.9f).at(time))
        val breathing = 1 + 0.03f * asleep * sin(time * 1.6f + row.index)

        row.avatar.draw(canvas, 50f, row.centerY, appearance * breathing, 14f * asleep, appearance)

        if (asleep > 0.6f)
            drawSleep(canvas, row, time)

        row.name.draw(canvas, WAVE_LEFT, row.centerY + 53f, appearance)
        row.last.draw(canvas, STAGE_WIDTH - SIDE, row.centerY + 53f, asleep)
    }

    private fun drawSleep(canvas: Canvas, row: Row, time: Float) {
        for (index in 0..2) {
            val life = (time * 0.42f + index / 3f + row.index * 0.21f) % 1f

            sleepPaint.color = withAlpha(palette.accent, sin(life * 3.14f))
            sleepPaint.textSize = lerp(10f, 21f, life)

            canvas.drawText(
                "z",
                66f + life * 18f + sin(life * 9f) * 3f,
                row.centerY - 20f - life * 34f,
                sleepPaint
            )
        }
    }
}