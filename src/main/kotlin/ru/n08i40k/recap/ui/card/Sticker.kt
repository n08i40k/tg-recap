package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect

internal class Sticker(
    private val lines: List<String>,
    private val size: Float,
    private val color: Int,
    private val die: Int
) {
    private companion object {
        const val DIE_SHARE = 0.235f
        const val MIN_DIE = 9f
        const val LINE_SHARE = 0.86f

        const val SHADOW_ALPHA = 0.28f
        const val RESTING_LIFT = 2f
        const val RAISED_LIFT = 20f
    }

    private val paint = textPaint(size, color, CardFonts.display).apply {
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }

    private val dieWidth = maxOf(MIN_DIE, size * DIE_SHARE)
    private val outline = Path()

    val width: Float
    val height: Float

    init {
        val bounds = Rect()
        val lineWidths = lines.map(paint::measureText)

        width = lineWidths.max()

        lines.forEachIndexed { index, line ->
            paint.getTextBounds(line, 0, line.length, bounds)

            val glyphs = Path()
            paint.getTextPath(line, 0, line.length, -lineWidths[index] / 2, 0f, glyphs)
            outline.addPath(glyphs, 0f, index * size * LINE_SHARE)
        }

        paint.getTextBounds("0", 0, 1, bounds)
        val capHeight = bounds.height().toFloat()

        height = capHeight + (lines.size - 1) * size * LINE_SHARE

        outline.offset(0f, capHeight - height / 2)
    }

    fun draw(
        canvas: Canvas,
        centerX: Float,
        centerY: Float,
        rotation: Float,
        scale: Float,
        lift: Float = 0f
    ) {
        if (scale <= 0f)
            return

        canvas.save()
        canvas.translate(centerX, centerY)
        canvas.rotate(rotation)
        canvas.scale(scale, scale)

        paint.style = Paint.Style.FILL_AND_STROKE
        paint.strokeWidth = dieWidth

        canvas.save()
        canvas.translate(0f, lerp(RESTING_LIFT, RAISED_LIFT, lift))
        paint.color = withAlpha(0, SHADOW_ALPHA * (1 - lift * 0.6f))
        canvas.drawPath(outline, paint)
        canvas.restore()

        paint.color = die
        canvas.drawPath(outline, paint)

        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawPath(outline, paint)

        canvas.restore()
    }
}

internal class Slap(private val start: Float) {
    private companion object {
        const val DURATION = 0.24f
        const val RAISED_SCALE = 1.7f
    }

    val landsAt = start + DURATION

    private val falling = Span(start, DURATION)

    fun isVisible(time: Float): Boolean =
        time > start

    fun liftAt(time: Float): Float =
        1 - falling.at(time).let { it * it }

    fun scaleAt(time: Float): Float {
        if (time < landsAt)
            return lerp(1f, RAISED_SCALE, liftAt(time))

        return 0.9f + 0.1f * springAt(time - landsAt, damping = 11f, frequency = 24f)
    }
}