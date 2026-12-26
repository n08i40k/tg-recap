package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.Emoji
import kotlin.math.ceil

internal object CardFonts {
    val regular: Typeface
        get() = AndroidUtilities.getTypeface(AndroidUtilities.TYPEFACE_ROBOTO_REGULAR)

    val medium: Typeface
        get() = AndroidUtilities.bold()

    val condensed: Typeface
        get() = AndroidUtilities.getTypeface("fonts/rcondensedbold.ttf")

    val display: Typeface
        get() = AndroidUtilities.getTypeface(AndroidUtilities.TYPEFACE_ROBOTO_EXTRA_BOLD) ?: medium
}

internal fun textPaint(size: Float, color: Int, typeface: Typeface): TextPaint =
    TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
        textSize = size
        this.color = color
        this.typeface = typeface
    }

internal fun headlinePaint(text: String, size: Float, color: Int, maxWidth: Float): TextPaint =
    textPaint(size, color, CardFonts.display).apply {
        textAlign = Paint.Align.CENTER

        val width = measureText(text)

        if (width > maxWidth)
            textSize = size * maxWidth / width
    }

internal class TextBlock(
    text: CharSequence,
    size: Float,
    color: Int,
    width: Float,
    typeface: Typeface = CardFonts.regular,
    alignment: Layout.Alignment = Layout.Alignment.ALIGN_CENTER,
    maxLines: Int = 4
) {
    private companion object {
    }

    private val paint = textPaint(size, color, typeface)

    private val layout = Emoji.replaceEmoji(text, paint.fontMetricsInt, false).let {
        StaticLayout.Builder
            .obtain(it, 0, it.length, paint, ceil(width).toInt())
            .setAlignment(alignment)
            .setTextDirection(TextDirectionHeuristics.LTR)
            .setIncludePad(false)
            .setLineSpacing(0f, 1.12f)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
    }

    val height: Float
        get() = layout.height.toFloat()

    fun draw(canvas: Canvas, left: Float, top: Float, alpha: Float = 1f) {
        if (alpha <= 0f)
            return

        paint.alpha = (alpha * 255).toInt()

        canvas.save()
        canvas.translate(left, top)
        layout.draw(canvas)
        canvas.restore()
    }
}