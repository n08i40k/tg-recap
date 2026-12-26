package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path

internal const val WHITE = 0xFFFFFFFF.toInt()
internal const val BLACK = 0xFF000000.toInt()

internal class Pen {
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    fun circle(canvas: Canvas, x: Float, y: Float, radius: Float, color: Int, alpha: Float = 1f) {
        if (radius <= 0f || alpha <= 0f)
            return

        fill.color = faded(color, alpha)
        canvas.drawCircle(x, y, radius, fill)
    }

    fun ring(
        canvas: Canvas,
        x: Float,
        y: Float,
        radius: Float,
        width: Float,
        color: Int,
        alpha: Float = 1f
    ) {
        if (radius <= 0f || alpha <= 0f)
            return

        stroke.color = faded(color, alpha)
        stroke.strokeWidth = width
        canvas.drawCircle(x, y, radius, stroke)
    }

    fun box(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        radius: Float,
        color: Int,
        alpha: Float = 1f
    ) {
        if (width <= 0f || height <= 0f || alpha <= 0f)
            return

        fill.color = faded(color, alpha)
        canvas.drawRoundRect(left, top, left + width, top + height, radius, radius, fill)
    }

    fun line(
        canvas: Canvas,
        fromX: Float,
        fromY: Float,
        toX: Float,
        toY: Float,
        width: Float,
        color: Int,
        alpha: Float = 1f
    ) {
        if (alpha <= 0f)
            return

        stroke.color = faded(color, alpha)
        stroke.strokeWidth = width
        canvas.drawLine(fromX, fromY, toX, toY, stroke)
    }

    fun shape(canvas: Canvas, path: Path, color: Int, alpha: Float = 1f) {
        if (alpha <= 0f)
            return

        fill.color = faded(color, alpha)
        canvas.drawPath(path, fill)
    }

    fun shockwave(canvas: Canvas, x: Float, y: Float, reach: Float, progress: Float, color: Int) {
        if (progress <= 0f || progress >= 1f)
            return

        val spread = Easing.outCubic(progress)

        ring(canvas, x, y, lerp(reach * 0.35f, reach, spread), lerp(14f, 1f, spread), color, 1 - spread)
    }

    private fun faded(color: Int, alpha: Float): Int =
        withAlpha(color, (color ushr 24) / 255f * alpha)
}

internal inline fun Canvas.placed(
    x: Float,
    y: Float,
    rotation: Float = 0f,
    scaleX: Float = 1f,
    scaleY: Float = scaleX,
    draw: () -> Unit
) {
    save()
    translate(x, y)

    if (rotation != 0f)
        rotate(rotation)

    if (scaleX != 1f || scaleY != 1f)
        scale(scaleX, scaleY)

    draw()
    restore()
}
