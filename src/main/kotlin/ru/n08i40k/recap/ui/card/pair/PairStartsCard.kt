package ru.n08i40k.recap.ui.card.pair

import android.graphics.Canvas
import android.graphics.Paint
import android.text.TextUtils
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import ru.n08i40k.recap.core.report.ConversationStart
import ru.n08i40k.recap.core.report.PairReport
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.CardEnvironment
import ru.n08i40k.recap.ui.card.CardFonts
import ru.n08i40k.recap.ui.card.CardFrame
import ru.n08i40k.recap.ui.card.HapticBeat
import ru.n08i40k.recap.ui.card.Label
import ru.n08i40k.recap.ui.card.LetterMotions
import ru.n08i40k.recap.ui.card.Span
import ru.n08i40k.recap.ui.card.lerp
import ru.n08i40k.recap.ui.card.placed
import ru.n08i40k.recap.ui.card.scatter
import ru.n08i40k.recap.ui.card.textPaint

internal class PairStartsCard private constructor(
    environment: CardEnvironment,
    pair: PairReport,
    private val myStarts: Int,
    private val theirStarts: Int
) : PairCard(environment, pair) {
    companion object {
        private const val MIN_CONVERSATIONS = 10
        private const val MAX_BLOCKS = 14
        private const val BLOCK_HEIGHT = 22f
        private const val BLOCK_STEP = 24f
        private const val GROUND = 506f
        private const val FALL_SECONDS = 0.26f
        private const val TEXT_PADDING = 26f
        private const val MAX_TEXT_WIDTH = 118f

        fun create(environment: CardEnvironment, pair: PairReport): PairStartsCard? {
            val person = pair.person

            return if (person.conversations >= MIN_CONVERSATIONS)
                PairStartsCard(
                    environment,
                    pair,
                    person.startedByMe,
                    person.conversations - person.startedByMe
                )
            else
                null
        }

        fun shownStarts(pair: PairReport): List<ConversationStart> {
            val (mine, theirs) = pair.person.conversationStarts.partition { it.isMine }
            val highest = maxOf(mine.size, theirs.size)

            return spread(mine, highest) + spread(theirs, highest)
        }

        // столб собран из разговоров всего периода, а не только последних
        private fun spread(starts: List<ConversationStart>, highest: Int): List<ConversationStart> {
            val blocks = (MAX_BLOCKS * starts.size / highest.toFloat()).roundToInt()
                .coerceIn(0, starts.size)

            return List(blocks) { starts[it * starts.size / blocks] }
        }
    }

    override val key = "starts"
    override val palette = environment.palette.plain()

    private val starts = shownStarts(pair)
    private val blockPaint = textPaint(14.5f, colors.ink, CardFonts.regular)
        .apply { textAlign = Paint.Align.CENTER }

    private inner class Block(private val date: Int, tower: Int, index: Int) {
        // тексты догружаются, пока идут предыдущие карточки
        var text: String? = null
            private set
        val width: Float
            get() = text?.let(blockPaint::measureText)?.plus(TEXT_PADDING) ?: emptyWidth

        private val emptyWidth = 46f + scatter(index * 5 + tower) * 70f
        val startsAt = 0.35f + index * 0.2f + tower * 0.08f
        val landsAt = startsAt + FALL_SECONDS
        val centerY = GROUND - BLOCK_HEIGHT / 2 - 1f - index * BLOCK_STEP
        val rotation = (scatter(index * 7 + tower) - 0.5f) * 3f

        fun loadText() {
            if (text == null)
                text = environment.startTexts[date]
                    ?.let { TextUtils.ellipsize(it, blockPaint, MAX_TEXT_WIDTH, TextUtils.TruncateAt.END) }
                    ?.toString()
        }
    }

    private inner class Tower(val isMine: Boolean, val count: Int) {
        val order = if (isMine) 0 else 1
        val color = if (isMine) colors.mine else colors.theirs
        val avatar = Avatar(isMine, 24f)

        val blocks = starts
            .filter { it.isMine == isMine }
            .mapIndexed { index, start -> Block(start.date, order, index) }

        val countPaint = textPaint(72f, color, CardFonts.condensed)
            .apply { textAlign = if (isMine) Paint.Align.RIGHT else Paint.Align.LEFT }

        val label = Label(
            if (isMine) Strings.card_pair_starts_mine() else Strings.card_pair_starts_theirs(peerName),
            17f,
            palette.text,
            CardFonts.regular,
            countPaint.textAlign,
            maxWidth = 152f
        )
    }

    private val theirTower = Tower(isMine = false, theirStarts)
    private val myTower = Tower(isMine = true, myStarts)
    private val towers = listOf(theirTower, myTower)
    private val finale = towers.maxOf { tower -> tower.blocks.lastOrNull()?.landsAt ?: 0f } + 0.3f

    private val winner = towers.maxBy { it.count }.takeIf { myStarts != theirStarts }

    override val images = towers.map { it.avatar.image }
    override val settledAt = finale + 1.6f
    override val hapticBeats =
        towers.flatMap { it.blocks }.map { HapticBeat(it.landsAt, 0.25f) } + HapticBeat(finale, 0.9f)

    private val title =
        title(Strings.title_pair_starts_lead(), Strings.title_pair_starts_main(), LetterMotions.stacked)

    override val description =
        "${Strings.card_pair_starts_mine()}: $myStarts. ${Strings.card_pair_starts_theirs(peerName)}: $theirStarts"

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time

        towers.forEach { drawTower(canvas, it, time) }
        pen.line(canvas, SIDE, GROUND + 2f, STAGE_WIDTH - SIDE, GROUND + 2f, 3f, palette.text, 0.2f)
        towers.forEach { drawCount(canvas, it, time) }
        title.draw(canvas, time)
    }

    private fun drawTower(canvas: Canvas, tower: Tower, time: Float) {
        var top = GROUND
        var jump = 0f

        for (block in tower.blocks) {
            val fall = Span(block.startsAt, FALL_SECONDS).at(time)

            if (fall <= 0f)
                continue

            block.loadText()

            val age = time - block.landsAt
            val squash = if (age > 0f) 0.4f * exp(-10f * age) * cos(26f * age) else 0f

            if (age >= 0f) {
                top = block.centerY - BLOCK_HEIGHT / 2 - 1f
                jump = exp(-7f * age) * sin((age / 0.32f).coerceAtMost(1f) * PI.toFloat()).coerceAtLeast(0f)
            }

            val x = if (tower.isMine) STAGE_WIDTH - SIDE - block.width / 2 else SIDE + block.width / 2

            canvas.placed(
                x,
                lerp(-40f, block.centerY, fall * fall),
                block.rotation,
                1 + squash * 0.3f,
                1 - squash
            ) {
                pen.box(
                    canvas,
                    -block.width / 2,
                    -BLOCK_HEIGHT / 2,
                    block.width,
                    BLOCK_HEIGHT,
                    BLOCK_HEIGHT / 2,
                    tower.color
                )
                block.text?.let { canvas.drawText(it, 0f, 5f, blockPaint) }
            }
        }

        val cheer =
            if (tower == winner && time > finale)
                abs(sin((time - finale) * 5f)) * exp(-0.9f * (time - finale)) * 20f
            else
                0f

        tower.avatar.draw(
            canvas,
            if (tower.isMine) STAGE_WIDTH - 62f else 62f,
            top - 28f - jump * 16f - cheer,
            alpha = Span(0.2f, 0.3f).at(time)
        )
    }

    private fun drawCount(canvas: Canvas, tower: Tower, time: Float) {
        val x = if (tower.isMine) STAGE_WIDTH - SIDE else SIDE
        val counted = Span(0.35f, finale - 0.35f).at(time)
        val scale = if (tower == winner && time > finale) 1 + 0.15f * exp(-6f * (time - finale)) else 1f

        canvas.placed(x, 574f, scaleX = scale) {
            canvas.drawText(labels.number((tower.count * counted).roundToInt()), 0f, 0f, tower.countPaint)
        }

        tower.label.draw(canvas, x, 602f, Span(0.5f, 0.3f).at(time))
    }
}