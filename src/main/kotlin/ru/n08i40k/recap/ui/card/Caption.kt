package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.text.Layout
import android.text.TextUtils

internal class CaptionStyle(
    val text: Int,
    val accent: Int,
    val size: Float = 17f,
)

// *слово* в строке набирается крупнее и акцентным цветом
internal class Caption(
    source: String,
    private val style: CaptionStyle,
    private val startsAt: Float,
    private val width: Float = 316f,
    private val alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
) {
    companion object {
        private const val ACCENT_SCALE = 1.4f
        private const val LINE_SCALE = 1.5f
        private const val SPACE_SHARE = 0.28f
        private const val WORD_DELAY = 0.06f
        private const val WORD_SECONDS = 0.42f
        private const val RISE = 16f

        fun fitName(name: String, size: Float, maxWidth: Float): String =
            TextUtils.ellipsize(
                name.replace("*", ""),
                textPaint(size * ACCENT_SCALE, 0, CardFonts.condensed),
                maxWidth,
                TextUtils.TruncateAt.END
            ).toString()
    }

    private class Word(
        val text: String,
        val isAccent: Boolean,
        val isGlued: Boolean,
        val width: Float,
    ) {
        var x = 0f
        var line = 0
    }

    private val textPaint = textPaint(style.size, style.text, CardFonts.regular)
    private val accentPaint = textPaint(style.size * ACCENT_SCALE, style.accent, CardFonts.condensed)
    private val space = style.size * SPACE_SHARE

    private val words = parse(source)
    private val lines = arrange()

    val lineHeight = style.size * LINE_SCALE
    val height = lines * lineHeight
    val endsAt = startsAt + words.size * WORD_DELAY + WORD_SECONDS

    private fun parse(source: String): List<Word> {
        val words = ArrayList<Word>()
        var endsWithSpace = true

        source.split('*').forEachIndexed { index, part ->
            val isAccent = index % 2 == 1
            part.split(' ').forEachIndexed { pieceIndex, piece ->
                if (piece.isEmpty()) {
                    endsWithSpace = true
                    return@forEachIndexed
                }

                val paint = if (isAccent) accentPaint else textPaint
                val isGlued = pieceIndex == 0 && !endsWithSpace

                words.add(Word(piece, isAccent, isGlued, paint.measureText(piece)))
                endsWithSpace = false
            }
        }

        return words
    }

    private fun arrange(): Int {
        var line = 0
        var x = 0f
        var lineStart = 0

        fun finishLine(end: Int) {
            val shift = when (alignment) {
                Layout.Alignment.ALIGN_NORMAL -> 0f
                Layout.Alignment.ALIGN_CENTER -> (width - x) / 2
                Layout.Alignment.ALIGN_OPPOSITE -> width - x
            }

            for (index in lineStart until end)
                words[index].x += shift
        }

        words.forEachIndexed { index, word ->
            val gap = if (index == lineStart || word.isGlued) 0f else space

            if (x + gap + word.width > width && index > lineStart) {
                finishLine(index)
                lineStart = index
                line++
                x = 0f
            }

            word.x = if (index == lineStart) 0f else x + gap
            word.line = line
            x = word.x + word.width
        }

        finishLine(words.size)

        return line + 1
    }

    fun draw(canvas: Canvas, time: Float, left: Float, firstBaseline: Float) =
        words.forEachIndexed { index, word ->
            val progress = Easing.outCubic(Span(startsAt + index * WORD_DELAY, WORD_SECONDS).at(time))

            if (progress <= 0f)
                return@forEachIndexed

            val paint = if (word.isAccent) accentPaint else textPaint

            paint.color = withAlpha(if (word.isAccent) style.accent else style.text, progress)

            canvas.drawText(
                word.text,
                left + word.x,
                firstBaseline + word.line * lineHeight + (1 - progress) * RISE,
                paint
            )
        }
}
