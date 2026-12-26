package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.TextPaint
import ru.n08i40k.recap.core.report.TermStats
import ru.n08i40k.recap.i18n.Strings
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal class ReactionsCard private constructor(environment: CardEnvironment) : RecapCard(environment) {
    companion object {
        private const val PILLS_PER_ROW = 3
        private const val MAX_OTHERS = 5
        private const val MIN_COUNT = 50

        private const val CENTER_Y = 262f
        private const val CHIP_X = 92f
        private const val CHIP_Y = 306f

        private const val CHARGE_AT = 0.85f
        private const val BLAST_AT = 1.65f
        private const val SETTLE_AT = 2.55f
        private const val OTHERS_AT = 3.3f
        private const val OTHERS_INTERVAL = 0.24f

        private const val MAIN_SIZE = 188f
        private const val MAIN_PILL_TOP = 124f
        private const val MAIN_PILL_HEIGHT = 150f
        private const val MAIN_X = 100f
        private const val MAIN_SCALE = 0.68f
        private const val PILL_GAP = 12f
        private const val PILL_IMAGE_SHARE = 0.52f
        private const val PILL_TEXT_SHARE = 0.44f
        private const val PILL_PADDING_SHARE = 0.36f
        private const val PILL_INNER_GAP = 7f

        private val ROW_HEIGHTS = listOf(100f, 72f)

        fun create(environment: CardEnvironment): ReactionsCard? =
            environment.report.expression.myReactions
                .takeIf { all -> all.sumOf { it.count } >= MIN_COUNT }
                ?.let { ReactionsCard(environment) }
    }

    override val key = "reactions"
    override val palette = environment.palette.plain()

    private val labels = environment.labels
    private val expression = environment.report.expression
    private val top = expression.myReactions.first()
    private val others = expression.myReactions.drop(1).take(MAX_OTHERS)
    private val given = expression.myReactions.sumOf { it.count }
    private val received = expression.receivedReactions.sumOf { it.count }
    private val totalsAt = OTHERS_AT + others.size * OTHERS_INTERVAL + 0.3f

    override val settledAt = totalsAt + 1.4f
    override val hapticBeats =
        listOf(HapticBeat(0.45f, 0.3f), HapticBeat(BLAST_AT, 1f, isBurst = true)) +
                others.indices.map { HapticBeat(OTHERS_AT + it * OTHERS_INTERVAL, 0.6f) }

    private val title = title(
        Strings.title_reactions_lead(),
        Strings.title_reactions_main(),
        LetterMotions.blastedAt(BLAST_AT)
    )

    private val main = EmojiImage(environment, iconOf(top.term), MAIN_SIZE, palette.onAccent)
    private val spark = EmojiImage(environment, iconOf(top.term), 30f, palette.text)
    private val pills = arrangePills()

    override val images = listOf(main, spark) + pills.map { it.image }

    private val message = Label(
        environment.phrasing.pick("reactions.sample", Strings.card_reactions_sample()),
        19f,
        palette.surfaceText,
        CardFonts.regular
    )

    private val chipCount = Label("1", 17f, palette.onAccent, align = Paint.Align.CENTER)

    private val bubble = Path().apply {
        addRoundRect(
            RectF(0f, 0f, maxOf(message.width + 36f, 200f), 78f),
            floatArrayOf(20f, 20f, 20f, 20f, 20f, 20f, 5f, 5f),
            Path.Direction.CW
        )
    }

    private val countPaint = textPaint(80f, palette.onAccent, CardFonts.condensed).apply {
        textAlign = Paint.Align.CENTER

        val width = measureText(labels.number(top.count))

        if (width > 146f)
            textSize = 80f * 146f / width
    }

    private val givenStat = stat(given, Strings.card_reactions_given(), totalsAt, size = 42f)

    private val receivedStat =
        stat(received, Strings.card_reactions_received(), totalsAt + 0.15f, size = 42f, align = Paint.Align.RIGHT)

    override val description =
        "${Strings.title_reactions_lead()} ${Strings.title_reactions_main()}: ${labels.number(top.count)}"

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time

        title.draw(canvas, time)
        drawMessage(canvas, time)
        drawBurst(canvas, spark, time - BLAST_AT, 180f, CENTER_Y, 40, 280f, 1f, seed = 0)
        pen.shockwave(canvas, 180f, CENTER_Y, 250f, Span(BLAST_AT, 0.65f).at(time), palette.accent)
        drawMainPill(canvas, time)
        drawMain(canvas, time, frame.tilt)
        pills.forEachIndexed { index, pill -> drawPill(canvas, pill, index, time) }
        drawTotals(canvas, time)
    }

    private fun drawMessage(canvas: Canvas, time: Float) {
        val alpha = Easing.outCubic(Span(0.1f, 0.35f).at(time)) * (1 - Span(CHARGE_AT, 0.35f).at(time))

        if (alpha <= 0f)
            return

        canvas.placed(56f, 246f - (1 - alpha) * 12f) {
            pen.shape(canvas, bubble, palette.surface, alpha)
            message.draw(canvas, 18f, 31f, alpha)

            val pop = springAt(time - 0.45f, 10f, 16f)

            canvas.placed(CHIP_X - 56f + 6f, CHIP_Y - 246f, scaleX = pop) {
                pen.box(canvas, -30f, -15f, 60f, 30f, 15f, palette.accent, alpha)
                spark.draw(canvas, -11f, 0f, 0.75f, alpha = alpha)
                chipCount.draw(canvas, 13f, 6f, alpha)
            }
        }
    }

    private fun drawMain(canvas: Canvas, time: Float, tilt: Float) {
        if (time < CHARGE_AT)
            return

        val flight = Easing.inOut(Span(CHARGE_AT, 0.4f).at(time))
        val settled = Easing.inOut(Span(SETTLE_AT, 0.5f).at(time))
        val charged = Span(CHARGE_AT, BLAST_AT - CHARGE_AT).at(time)

        val scale =
            if (time < BLAST_AT)
                lerp(0.12f, 0.72f, Easing.outCubic(charged)) - 0.12f * charged * charged * charged * charged +
                        noise(time * 60) * 0.03f * charged
            else
                lerp(0.62f, 1.1f, springAt(time - BLAST_AT + 1e-4f, 6f, 14f)) *
                        (1 + 0.025f * sin(time * 5).coerceAtLeast(0f))

        main.draw(
            canvas,
            lerp(lerp(CHIP_X, STAGE_WIDTH / 2, flight), MAIN_X, settled),
            lerp(lerp(CHIP_Y, CENTER_Y, flight), MAIN_PILL_TOP + MAIN_PILL_HEIGHT / 2, settled),
            scale * lerp(1f, MAIN_SCALE / 1.1f, settled),
            tilt * 5f - 6f * settled
        )
    }

    private fun drawBurst(
        canvas: Canvas,
        image: EmojiImage,
        seconds: Float,
        x: Float,
        y: Float,
        count: Int,
        power: Float,
        size: Float,
        seed: Int
    ) {
        if (seconds !in 0f..2.4f)
            return

        for (index in 0 until count) {
            val age = seconds - scatter(index + seed) * 0.18f

            if (age !in 0f..2.2f)
                continue

            val angle = scatter(index + 40 + seed) * 2 * PI.toFloat()
            val distance = power * (0.45f + scatter(index + 80 + seed) * 0.9f) *
                    Easing.outCubic((age / 1.6f).coerceAtMost(1f))

            image.draw(
                canvas,
                x + cos(angle) * distance,
                y + sin(angle) * distance + age * age * 70f,
                size * (0.55f + scatter(index + seed) * 0.9f),
                (scatter(index + 9) - 0.5f) * age * 170f,
                1 - Span(1.1f, 1f).at(age)
            )
        }
    }

    private class Pill(
        val image: EmojiImage,
        val number: String,
        val paint: TextPaint,
        val centerX: Float,
        val centerY: Float,
        val width: Float,
        val height: Float,
        val background: Int
    ) {
        private val contentWidth = image.size + PILL_INNER_GAP + paint.measureText(number)

        val imageX = -contentWidth / 2 + image.size / 2
        val numberX = contentWidth / 2 - paint.measureText(number)
    }

    private fun arrangePills(): List<Pill> {
        val rows = listOf(others.take(PILLS_PER_ROW - 1), others.drop(PILLS_PER_ROW - 1))
        val pills = ArrayList<Pill>()
        var top = MAIN_PILL_TOP + MAIN_PILL_HEIGHT + PILL_GAP

        rows.filter { it.isNotEmpty() }.forEachIndexed { rowIndex, row ->
            val height = ROW_HEIGHTS[rowIndex]
            val ink = if (rowIndex == 0) palette.onOutBubble else palette.surfaceText
            val background = if (rowIndex == 0) palette.outBubble else palette.surfaceHighlight

            arrangeRow(row, top, height, background, ink, pills)
            top += height + PILL_GAP
        }

        return pills
    }

    private fun arrangeRow(
        row: List<TermStats>,
        top: Float,
        height: Float,
        background: Int,
        ink: Int,
        pills: MutableList<Pill>
    ) {
        val available = STAGE_WIDTH - SIDE * 2 - PILL_GAP * (row.size - 1)
        val paint = textPaint(height * PILL_TEXT_SHARE, ink, CardFonts.condensed)

        val natural = row.map {
            height * (PILL_IMAGE_SHARE + PILL_PADDING_SHARE) + PILL_INNER_GAP +
                    paint.measureText(labels.number(it.count))
        }

        val shrink = (available / natural.sum()).coerceAtMost(1f)
        val spare = available - natural.sum() * shrink
        val total = row.sumOf { it.count }.toFloat()
        var left = SIDE

        paint.textSize *= shrink

        row.forEachIndexed { index, reaction ->
            val width = natural[index] * shrink + spare * reaction.count / total
            val imageSize = height * PILL_IMAGE_SHARE * shrink

            pills.add(
                Pill(
                    EmojiImage(environment, iconOf(reaction.term), imageSize, ink),
                    labels.number(reaction.count),
                    paint,
                    left + width / 2,
                    top + height / 2,
                    width,
                    height,
                    background
                )
            )

            left += width + PILL_GAP
        }
    }

    private fun drawMainPill(canvas: Canvas, time: Float) {
        val unrolled = Easing.outCubic(Span(SETTLE_AT + 0.25f, 0.55f).at(time))

        if (unrolled <= 0f)
            return

        val width = lerp(MAIN_PILL_HEIGHT, STAGE_WIDTH - SIDE * 2, unrolled)

        pen.box(
            canvas,
            SIDE,
            MAIN_PILL_TOP,
            width,
            MAIN_PILL_HEIGHT,
            MAIN_PILL_HEIGHT / 2,
            palette.accent,
            (unrolled * 3).coerceAtMost(1f)
        )

        val counted = Easing.outCubic(Span(SETTLE_AT + 0.4f, 1f).at(time))
        val scale = springAt(time - SETTLE_AT - 0.4f, 8f, 14f)

        if (scale <= 0f)
            return

        canvas.placed(252f, MAIN_PILL_TOP + MAIN_PILL_HEIGHT / 2, scaleX = scale) {
            canvas.drawText(
                labels.number((top.count * counted).roundToInt()),
                0f,
                countPaint.textSize * 0.36f,
                countPaint
            )
        }
    }

    private fun drawPill(canvas: Canvas, pill: Pill, index: Int, time: Float) {
        val seconds = time - OTHERS_AT - index * OTHERS_INTERVAL
        val scale = springAt(seconds, 8f, 14f)

        if (scale <= 0f)
            return

        canvas.placed(pill.centerX, pill.centerY, scaleX = scale) {
            pen.box(
                canvas,
                -pill.width / 2,
                -pill.height / 2,
                pill.width,
                pill.height,
                pill.height / 2,
                pill.background
            )

            val beat = 1 + 0.07f * sin(time * 3 - index * 1.3f).coerceAtLeast(0f)

            pill.image.draw(canvas, pill.imageX, 0f, beat)
            canvas.drawText(pill.number, pill.numberX, pill.paint.textSize * 0.36f, pill.paint)
        }

        drawBurst(
            canvas,
            pill.image,
            seconds,
            pill.centerX,
            pill.centerY,
            8,
            90f,
            0.4f,
            seed = index * 50 + 100
        )
    }

    private fun drawTotals(canvas: Canvas, time: Float) {
        givenStat.draw(canvas, time, SIDE, 556f)

        if (received > 0)
            receivedStat.draw(canvas, time, STAGE_WIDTH - SIDE, 556f)
    }
}