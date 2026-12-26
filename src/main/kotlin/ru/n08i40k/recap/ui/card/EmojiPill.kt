package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.text.TextPaint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal fun drawBurst(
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

internal class EmojiPill(
    val image: EmojiImage,
    private val number: String,
    private val paint: TextPaint,
    private val centerX: Float,
    private val centerY: Float,
    private val width: Float,
    private val height: Float,
    private val background: Int
) {
    companion object {
        const val INNER_GAP = 7f
    }

    private val contentWidth = image.size + INNER_GAP + paint.measureText(number)
    private val imageX = -contentWidth / 2 + image.size / 2
    private val numberX = contentWidth / 2 - paint.measureText(number)

    fun draw(canvas: Canvas, pen: Pen, index: Int, seconds: Float, time: Float) {
        val scale = springAt(seconds, 8f, 14f)

        if (scale <= 0f)
            return

        canvas.placed(centerX, centerY, scaleX = scale) {
            pen.box(canvas, -width / 2, -height / 2, width, height, height / 2, background)

            val beat = 1 + 0.07f * sin(time * 3 - index * 1.3f).coerceAtLeast(0f)

            image.draw(canvas, imageX, 0f, beat)
            canvas.drawText(number, numberX, paint.textSize * 0.36f, paint)
        }

        drawBurst(canvas, image, seconds, centerX, centerY, 8, 90f, 0.4f, seed = index * 50 + 100)
    }
}
