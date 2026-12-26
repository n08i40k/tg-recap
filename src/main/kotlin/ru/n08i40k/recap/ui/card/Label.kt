package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextUtils

internal class Label(
    text: String,
    size: Float,
    private val color: Int,
    typeface: Typeface = CardFonts.condensed,
    align: Paint.Align = Paint.Align.LEFT,
    maxWidth: Float = Float.MAX_VALUE
) {
    private val paint = textPaint(size, color, typeface).apply { textAlign = align }

    private val text = TextUtils.ellipsize(text, paint, maxWidth, TextUtils.TruncateAt.END).toString()

    val width = paint.measureText(this.text)

    fun draw(canvas: Canvas, x: Float, baseline: Float, alpha: Float = 1f) {
        if (alpha <= 0f)
            return

        paint.color = withAlpha(color, alpha)
        canvas.drawText(text, x, baseline, paint)
    }
}

internal class StatFigure(
    private val valueAt: (progress: Float) -> String,
    label: String,
    size: Float,
    private val color: Int,
    labelColor: Int,
    private val startsAt: Float,
    align: Paint.Align = Paint.Align.LEFT,
    maxWidth: Float = 150f
) {
    private companion object {
        const val COUNT_SECONDS = 0.9f
        const val LABEL_GAP = 23f
    }

    private val paint = textPaint(size, color, CardFonts.condensed).apply {
        textAlign = align

        val width = measureText(valueAt(1f))

        if (width > maxWidth)
            textSize = size * maxWidth / width
    }

    private val label = Label(label, 17f, labelColor, CardFonts.regular, align, maxWidth)

    fun draw(canvas: Canvas, time: Float, x: Float, baseline: Float) {
        val seconds = time - startsAt

        if (seconds <= 0f)
            return

        val progress = Easing.outCubic((seconds / COUNT_SECONDS).coerceAtMost(1f))
        val rise = 1 - springAt(seconds, damping = 9f, frequency = 14f)

        paint.color = withAlpha(color, seconds * 5)
        canvas.drawText(valueAt(progress), x, baseline + rise * 22f, paint)
        label.draw(canvas, x, baseline + LABEL_GAP, (seconds - 0.2f) * 4)
    }
}
