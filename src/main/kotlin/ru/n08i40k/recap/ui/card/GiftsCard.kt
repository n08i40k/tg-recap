package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import ru.n08i40k.recap.core.palette.CardTone
import ru.n08i40k.recap.i18n.Strings
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

internal class GiftsCard private constructor(
    environment: CardEnvironment,
    private val figures: List<Pair<Int, String>>,
    prize: String
) : RecapCard(environment) {
    companion object {
        private const val MAX_DETAILS = 3
        private const val MAX_SIDE_GIFTS = 3
        private const val PRIZE_SIZE = 176f
        private const val TOY_SIZE = 46f
        private const val DETAILS_HEIGHT = 84f

        private const val PILE_ROWS = 4
        private const val PILE_COLUMNS = 8
        private const val PRIZE_ROW = 2
        private const val PRIZE_X = 204f
        private const val PRIZE_Y = 326f
        private const val PRIZE_SCALE = 0.32f
        private const val PRIZE_ROTATION = -14f
        private const val CLAW_REACH = 46f

        private const val MOVE_AT = 0.5f
        private const val MOVE_SECONDS = 1.3f
        private const val PRESS_AT = 1.85f
        private const val LOWER_AT = 1.95f
        private const val GRAB_AT = 2.9f
        private const val LIFT_AT = 3.1f
        private const val REVEAL_AT = 3.95f
        private const val FIGURES_AT = 4.4f

        private const val GLASS_LEFT = 34f
        private const val GLASS_TOP = 104f
        private const val GLASS_WIDTH = 292f
        private const val GLASS_HEIGHT = 300f
        private const val PANEL_TOP = 418f
        private const val PANEL_HEIGHT = 200f

        private const val STEEL = 0xFFE8DCE4.toInt()
        private const val GOLD = 0xFFFFD58A.toInt()

        private val TOYS = listOf("🧸", "🎁", "🌹", "🎂", "💐", "🚀", "🏆", "💍")

        fun create(environment: CardEnvironment): GiftsCard? {
            val account = environment.report.account
                ?: return null

            val gifts = account.gifts ?: 0

            val figures = listOf(
                gifts to Strings.card_gifts_gifts(gifts),
                (account.starsReceived?.toInt() ?: 0) to Strings.card_gifts_stars_received(),
                (account.starsSpent?.toInt() ?: 0) to Strings.card_gifts_stars_spent(),
                (account.stories ?: 0).let { it to Strings.card_gifts_stories(it) }
            )
                .filter { it.first > 0 }

            if (figures.isEmpty())
                return null

            return GiftsCard(environment, figures, if (gifts > 0) "🧸" else "⭐")
        }
    }

    private class Toy(
        val row: Int,
        val x: Float,
        val y: Float,
        val rotation: Float,
        val scale: Float,
        val kind: Int,
    )

    override val key = "account"
    override val palette = environment.palette.solid(CardTone.VIVID)

    private val labels = environment.labels
    private val details = figures.drop(1).take(MAX_DETAILS)

    override val settledAt = FIGURES_AT + details.size * 0.2f + 1.6f
    override val hapticBeats = listOf(
        HapticBeat(PRESS_AT, 0.6f),
        HapticBeat(GRAB_AT, 0.8f),
        HapticBeat(REVEAL_AT + 0.1f, 1f, isBurst = true)
    )

    private val title = title(
        Strings.title_gifts_lead(),
        Strings.title_gifts_main(),
        LetterMotions.craned
    )

    private val prizeImage = EmojiImage(environment, RowIcon.Emoji(prize), PRIZE_SIZE, palette.text)
    private val prizeGift = environment.gifts.firstOrNull()?.let { GiftImage(environment, it, PRIZE_SIZE) }
    private val toyGifts = environment.gifts.map { GiftImage(environment, it, TOY_SIZE) }

    override val images =
        if (prizeGift != null)
            toyGifts + prizeGift
        else
            listOf(prizeImage)

    private val pileGifts = toyGifts.drop(1).ifEmpty { toyGifts }
    private val toyEmojis = TOYS.filter { it != prize }
    private val pile = scatterToys(pileGifts.size.takeIf { it > 0 } ?: toyEmojis.size)

    private val toyPaint = textPaint(40f, WHITE, CardFonts.regular)
        .apply { textAlign = Paint.Align.CENTER }

    private val headline = figures.first()
    private val headlinePaint = textPaint(74f, WHITE, CardFonts.condensed)
    private val headlineLabel = Label(headline.second, 22f, GOLD, maxWidth = 150f)
    private val sideGifts = toyGifts.drop(1).take(MAX_SIDE_GIFTS)

    private val detailPaint = textPaint(28f, WHITE, CardFonts.condensed)
        .apply { textAlign = Paint.Align.CENTER }

    private val detailWidth = GLASS_WIDTH / details.size.coerceAtLeast(1)
    private val detailLabels = details.map { (_, label) ->
        Label(briefLabelOf(label), 13.5f, WHITE, CardFonts.regular, Paint.Align.CENTER, detailWidth - 8f)
    }

    private fun scatterToys(kinds: Int): List<Toy> {
        val toys = ArrayList<Toy>()

        for (row in PILE_ROWS - 1 downTo 0)
            for (column in 0 until PILE_COLUMNS) {
                val seed = row * PILE_COLUMNS + column
                val x = 46f + column * 38.5f + row % 2 * 17f + (scatter(seed + 3) - 0.5f) * 24f
                val y = GLASS_TOP + GLASS_HEIGHT - 20f - row * 25f + (scatter(seed + 60) - 0.5f) * 18f

                val neighbours = toys
                    .filter { hypot(it.x - x, it.y - y) < 52f }
                    .map { it.kind }

                val kind = (0 until kinds)
                    .minBy { kind -> neighbours.count { it == kind } + scatter(seed * 13 + kind) * 0.9f }

                toys.add(
                    Toy(
                        row,
                        x,
                        y,
                        (scatter(seed + 120) - 0.5f) * 80f,
                        0.85f + scatter(seed + 180) * 0.35f,
                        kind
                    )
                )
            }

        return toys
    }

    private fun briefLabelOf(label: String): String =
        when (label) {
            Strings.card_gifts_stars_received() -> Strings.card_gifts_received()
            Strings.card_gifts_stars_spent() -> Strings.card_gifts_spent()
            else -> label
        }

    private val glass = Path().apply {
        addRoundRect(
            RectF(GLASS_LEFT, GLASS_TOP, GLASS_LEFT + GLASS_WIDTH, GLASS_TOP + GLASS_HEIGHT),
            13f,
            13f,
            Path.Direction.CW
        )
    }

    private val panel = Path().apply {
        addRoundRect(
            RectF(GLASS_LEFT, PANEL_TOP, GLASS_LEFT + GLASS_WIDTH, PANEL_TOP + PANEL_HEIGHT),
            13f,
            13f,
            Path.Direction.CW
        )
    }

    private val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f,
            GLASS_TOP,
            0f,
            GLASS_TOP + GLASS_HEIGHT,
            environment.palette.companion(-30.0, 0.44),
            environment.palette.companion(-20.0, 0.24),
            Shader.TileMode.CLAMP
        )
    }

    private val reflection = Path().apply {
        moveTo(74f, GLASS_TOP)
        lineTo(122f, GLASS_TOP)
        lineTo(50f, GLASS_TOP + GLASS_HEIGHT)
        lineTo(2f, GLASS_TOP + GLASS_HEIGHT)
        close()
    }

    private val claw = Path()
    private val ray = Path()

    override val description =
        figures.joinToString { (value, label) -> "${labels.number(value)} $label" }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time

        pen.box(canvas, 18f, 92f, STAGE_WIDTH - 36f, 540f, 24f, BLACK, 0.18f)
        pen.box(canvas, 20f, 90f, STAGE_WIDTH - 40f, 540f, 23f, palette.surface)
        pen.box(canvas, 32f, 92f, STAGE_WIDTH - 64f, 1.6f, 0.8f, WHITE, 0.3f)

        for (lamp in 0 until 12) {
            val isLit = (time * 5).toInt() % 2 == lamp % 2 || time > REVEAL_AT

            pen.circle(canvas, 47f + lamp * 24.2f, 411f, 3.1f, GOLD, if (isLit) 1f else 0.3f)
        }

        drawGlass(canvas, time, frame.tilt)
        drawPanel(canvas, time)
        title.draw(canvas, time)
    }

    private fun drawGlass(canvas: Canvas, time: Float, tilt: Float) {
        val moved = Easing.inOut(Span(MOVE_AT, MOVE_SECONDS).at(time))
        val lowered = Easing.inOut(Span(LOWER_AT, 0.9f).at(time))
        val lifted = Easing.inOut(Span(LIFT_AT, 0.8f).at(time))
        val depth = lowered - lifted
        val revealed = time - REVEAL_AT

        val cartX = lerp(80f, PRIZE_X, moved)
        val clawY = lerp(GLASS_TOP + 30f, PRIZE_Y - CLAW_REACH, depth)
        val sway = sin(time * 6) * 0.05f * (1 - lowered) + tilt * 0.06f
        val clawX = cartX + sin(sway) * (clawY - GLASS_TOP)

        canvas.save()
        canvas.clipPath(glass)
        canvas.drawPath(glass, glassPaint)

        val nudge = Span(GRAB_AT - 0.25f, 0.5f).at(time).let { sin(it * PI.toFloat() * 3) * (1 - it) }

        val held = Easing.smooth(Span(GRAB_AT, 0.15f).at(time))

        pile.filter { it.row >= PRIZE_ROW }.forEach { drawToy(canvas, it, nudge) }

        if (revealed <= 0f)
            drawPrizeImage(
                canvas,
                lerp(PRIZE_X, clawX, held),
                lerp(PRIZE_Y - nudge * 4f * (1 - held), clawY + CLAW_REACH, held),
                PRIZE_SCALE,
                lerp(PRIZE_ROTATION, 0f, held)
            )

        pile.filter { it.row < PRIZE_ROW }.forEach { drawToy(canvas, it, nudge) }

        pen.line(
            canvas,
            GLASS_LEFT,
            GLASS_TOP + 14f,
            GLASS_LEFT + GLASS_WIDTH,
            GLASS_TOP + 14f,
            4f,
            STEEL,
            0.6f
        )
        pen.box(canvas, cartX - 20f, GLASS_TOP + 6f, 40f, 16f, 4f, STEEL)
        pen.line(canvas, cartX, GLASS_TOP + 20f, clawX, clawY, 2.5f, STEEL, 0.85f)

        canvas.placed(clawX, clawY, Math.toDegrees(-sway.toDouble()).toFloat()) {
            drawClaw(canvas, if (revealed > 0f) 0f else Span(GRAB_AT - 0.1f, 0.2f).at(time))
        }

        if (revealed > 0f)
            drawPrize(canvas, revealed, clawX, clawY + CLAW_REACH, time, tilt)

        pen.shape(canvas, reflection, WHITE, 0.08f)
        canvas.restore()
    }

    private fun drawToy(canvas: Canvas, toy: Toy, nudge: Float) =
        canvas.placed(toy.x, toy.y - nudge * 4f * toy.row, toy.rotation + nudge * 8f, toy.scale) {
            if (toyGifts.isEmpty())
                canvas.drawText(toyEmojis[toy.kind], 0f, 14f, toyPaint)
            else
                pileGifts[toy.kind].draw(canvas, 0f, 0f)
        }

    private fun drawClaw(canvas: Canvas, closed: Float) {
        pen.box(canvas, -15f, -4f, 30f, 17f, 6f, STEEL)
        pen.stroke.color = STEEL
        pen.stroke.strokeWidth = 5f

        val spread = lerp(1.05f, 0.55f, closed)

        for (side in listOf(-1f, 1f)) {
            claw.rewind()
            claw.moveTo(side * 9f, 10f)
            claw.lineTo(side * (12f + 26f * spread), 28f)
            claw.lineTo(side * (4f + 20f * spread), 52f)
            canvas.drawPath(claw, pen.stroke)
        }
    }

    private fun drawPrizeImage(
        canvas: Canvas,
        centerX: Float,
        centerY: Float,
        scale: Float,
        rotation: Float = 0f
    ) =
        prizeGift?.draw(canvas, centerX, centerY, scale, rotation)
            ?: prizeImage.draw(canvas, centerX, centerY, scale, rotation)

    private fun drawPrize(
        canvas: Canvas,
        seconds: Float,
        fromX: Float,
        fromY: Float,
        time: Float,
        tilt: Float
    ) {
        val pop = springAt(seconds, 5f, 8f)
        val centerY = GLASS_TOP + GLASS_HEIGHT / 2

        pen.box(
            canvas,
            GLASS_LEFT,
            GLASS_TOP,
            GLASS_WIDTH,
            GLASS_HEIGHT,
            0f,
            BLACK,
            (seconds * 1.6f).coerceAtMost(0.6f)
        )

        for (index in 0 until 16) {
            val angle = index / 16f * 2 * PI.toFloat() + time * 0.12f

            ray.rewind()
            ray.moveTo(180f, centerY)
            ray.lineTo(180f + cos(angle) * 250f, centerY + sin(angle) * 250f)
            ray.lineTo(180f + cos(angle + 0.19f) * 250f, centerY + sin(angle + 0.19f) * 250f)
            ray.close()

            pen.shape(canvas, ray, GOLD, 0.17f * pop.coerceIn(0f, 1f))
        }

        drawPrizeImage(
            canvas,
            lerp(fromX, 180f, pop),
            lerp(fromY, centerY, pop),
            lerp(PRIZE_SCALE, 1.12f, pop),
            sin(time * 2) * 3f + tilt * 6f
        )
    }

    private fun drawPanel(canvas: Canvas, time: Float) {
        canvas.save()
        canvas.clipPath(panel)
        pen.box(
            canvas,
            GLASS_LEFT,
            PANEL_TOP,
            GLASS_WIDTH,
            PANEL_HEIGHT,
            0f,
            environment.palette.companion(-20.0, 0.24)
        )

        val away = Easing.inOut(Span(REVEAL_AT + 0.1f, 0.5f).at(time))

        if (away < 1f)
            canvas.placed(0f, away * 215f) { drawControls(canvas, time) }

        val detailsHeight = if (details.isEmpty()) 0f else DETAILS_HEIGHT

        drawHeadline(canvas, time, PANEL_TOP + (PANEL_HEIGHT - detailsHeight) / 2)
        drawDetails(canvas, time, PANEL_TOP + PANEL_HEIGHT - detailsHeight)

        canvas.restore()
    }

    private fun drawHeadline(canvas: Canvas, time: Float, centerY: Float) {
        val shown = Easing.outCubic(Span(FIGURES_AT, 0.5f).at(time))

        if (shown <= 0f)
            return

        val counted = Easing.outCubic(Span(FIGURES_AT, 1f).at(time))
        val value = labels.number((headline.first * counted).roundToInt())
        val top = centerY + (1 - shown) * 40f

        headlinePaint.alpha = (shown * 255).toInt()
        canvas.drawText(value, 50f, top + 16f, headlinePaint)
        headlineLabel.draw(canvas, 51f, top + 42f, shown)

        sideGifts.forEachIndexed { index, gift ->
            val scale = springAt(time - FIGURES_AT - 0.3f - index * 0.12f, 7f, 11f)

            gift.draw(
                canvas,
                STAGE_WIDTH - 66f - index * 38f,
                centerY + 4f,
                scale * (1.25f - index * 0.12f),
                (index - 1) * 9f
            )
        }
    }

    private fun drawDetails(canvas: Canvas, time: Float, top: Float) =
        details.forEachIndexed { index, (value, _) ->
            val startsAt = FIGURES_AT + 0.4f + index * 0.2f
            val shown = Easing.outCubic(Span(startsAt, 0.5f).at(time))

            if (shown <= 0f)
                return@forEachIndexed

            val counted = Easing.outCubic(Span(startsAt, 0.9f).at(time))
            val left = GLASS_LEFT + detailWidth * index
            val shift = (1 - shown) * 30f

            pen.box(canvas, left, top + shift, detailWidth - 1f, DETAILS_HEIGHT, 0f, WHITE, 0.1f * shown)

            detailPaint.alpha = (shown * 255).toInt()
            canvas.drawText(
                labels.number((value * counted).roundToInt()),
                left + detailWidth / 2,
                top + 42f + shift,
                detailPaint
            )
            detailLabels[index].draw(canvas, left + detailWidth / 2, top + 63f + shift, shown * 0.8f)
        }

    private fun drawControls(canvas: Canvas, time: Float) {
        pen.box(canvas, 58f, 552f, 98f, 24f, 12f, BLACK, 0.45f)

        val lean = sin(Span(MOVE_AT, MOVE_SECONDS).at(time) * PI.toFloat()) * 26f

        canvas.placed(107f, 561f, lean) {
            pen.line(canvas, 0f, 0f, 0f, -64f, 9f, STEEL)
            pen.circle(canvas, 0f, -70f, 21f, palette.outBubble)
            pen.circle(canvas, -6f, -77f, 6.5f, WHITE, 0.45f)
        }

        val pressed = if (time > PRESS_AT && time < PRESS_AT + 0.35f) 7f else 0f

        pen.circle(canvas, 246f, 543f, 43f, BLACK, 0.45f)
        pen.circle(canvas, 246f, 535f, 37f, environment.palette.companion(0.0, 0.40))
        pen.circle(canvas, 246f, 526f + pressed, 37f, environment.palette.companion(0.0, 0.66))
        pen.circle(canvas, 234f, 514f + pressed, 8f, WHITE, 0.45f)
    }
}