package ru.n08i40k.recap.ui.card.channel

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.CardEnvironment
import ru.n08i40k.recap.ui.card.CardFonts
import ru.n08i40k.recap.ui.card.CardFrame
import ru.n08i40k.recap.ui.card.Easing
import ru.n08i40k.recap.ui.card.HapticBeat
import ru.n08i40k.recap.ui.card.Label
import ru.n08i40k.recap.ui.card.LetterMotions
import ru.n08i40k.recap.ui.card.Span
import ru.n08i40k.recap.ui.card.lerp
import ru.n08i40k.recap.ui.card.placed
import ru.n08i40k.recap.ui.card.scatter
import ru.n08i40k.recap.ui.card.textPaint
import kotlin.math.abs
import kotlin.math.roundToInt

internal class ChannelViewsCard private constructor(
    environment: CardEnvironment,
    content: ChannelContent
) : ChannelCard(environment, content) {
    companion object {
        private const val MIN_VIEWS = 100
        private const val NUMBER_WIDTH = 312f
        private const val MAX_NUMBER_HEIGHT = 210f
        private const val NUMBER_CENTER = 256f
        private const val EYE_STEP_X = 12.4f
        private const val EYE_STEP_Y = 9.4f
        private const val EYE_SECONDS = 1.2f
        private const val GATHERED_AT = 2.7f
        private const val BLINK_AT = 2.9f
        private const val BLINK_INTERVAL = 4f
        private const val BLINK_SPEED = 330f

        fun create(environment: CardEnvironment, content: ChannelContent): ChannelViewsCard? =
            content.report
                .takeIf { it.views >= MIN_VIEWS }
                ?.let { ChannelViewsCard(environment, content) }
    }

    private class Eye(val x: Float, val y: Float)

    override val key = "channel_views"
    override val palette = environment.palette.plain()
    override val settledAt = GATHERED_AT + 1.8f
    override val hapticBeats =
        List(8) { HapticBeat(0.6f + it * 0.25f, 0.2f + it * 0.05f) } + HapticBeat(GATHERED_AT, 0.8f)

    private val total = compact(channel.views)
    private val eyes = placeEyes(total.digits)

    private val main =
        if (channel.period == RecapPeriod.ofYear(channel.period.start.year))
            Strings.title_channel_views_year()
        else
            Strings.title_channel_views_period()

    private val title = title(Strings.title_channel_views_lead(), main, LetterMotions.risen)
    private val unit = Label(total.unit, 58f, palette.text, align = Paint.Align.RIGHT)

    private val typical = channel.typicalViews
        ?.let { stat(it, Strings.card_channel_views_typical(), GATHERED_AT + 0.2f, size = 60f) }

    private val reach = channel.reach?.takeIf { it <= 1 }?.let {
        stat(
            (it * 100).roundToInt(),
            Strings.card_channel_views_reach(),
            GATHERED_AT + 0.5f,
            size = 60f,
            align = Paint.Align.RIGHT
        ) { percent -> "${labels.number(percent)}%" }
    }

    private val eye = Path().apply {
        moveTo(-6.4f, 0f)
        quadTo(0f, -8.4f, 6.4f, 0f)
        quadTo(0f, 8.4f, -6.4f, 0f)
        close()
    }

    override val description = "${Strings.title_channel_views_lead()} $main: $total"

    // число рисуется на маленькой картинке, и на каждый её закрашенный участок садится глаз
    private fun placeEyes(digits: String): List<Eye> {
        val paint = textPaint(100f, Color.BLACK, CardFonts.display)
        val size = minOf(100f * NUMBER_WIDTH / paint.measureText(digits), MAX_NUMBER_HEIGHT / 0.72f)
        paint.textSize = size

        val width = paint.measureText(digits).roundToInt().coerceAtLeast(1)
        val height = (size * 0.9f).roundToInt()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8)
        Canvas(bitmap).drawText(digits, 0f, size * 0.78f, paint)

        val eyes = ArrayList<Eye>()
        var y = EYE_STEP_Y / 2
        var row = 0

        while (y < height) {
            var x = if (row % 2 == 0) EYE_STEP_X / 2 else EYE_STEP_X

            while (x < width) {
                if (Color.alpha(bitmap.getPixel(x.toInt(), y.toInt())) > 127)
                    eyes.add(Eye(STAGE_WIDTH / 2 - width / 2f + x, NUMBER_CENTER - height / 2f + y))

                x += EYE_STEP_X
            }

            y += EYE_STEP_Y
            row++
        }

        bitmap.recycle()

        return eyes
    }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time

        eyes.forEachIndexed { index, eye -> drawEye(canvas, eye, index, time) }

        unit.draw(canvas, STAGE_WIDTH - SIDE, 420f, Span(2.4f, 0.4f).at(time))
        title.draw(canvas, time)
        typical?.draw(canvas, time, SIDE, 540f)
        reach?.draw(canvas, time, STAGE_WIDTH - SIDE, 540f)
    }

    private fun drawEye(canvas: Canvas, place: Eye, index: Int, time: Float) {
        val start = 0.2f + scatter(index) * 1.3f

        if (time < start)
            return

        val flight = Easing.outCubic(Span(start, EYE_SECONDS).at(time))
        val x = lerp(scatter(index + 9) * 420f - 30f, place.x, flight)
        val y = lerp(scatter(index + 30) * 760f - 60f, place.y, flight)

        val wave = if (time > BLINK_AT) (time - BLINK_AT) % BLINK_INTERVAL * BLINK_SPEED - 30f else -100f
        val openness = if (abs(x - wave) < 22f) 0.12f else 1f

        canvas.placed(x, y, (1 - flight) * 170f, 1f, openness) {
            pen.shape(canvas, eye, if (index % 6 == 0) palette.text else palette.accent)
            pen.circle(canvas, 0f, 0f, 2f, palette.gradient.first())
        }
    }
}