package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.graphics.Path
import java.text.Bidi
import java.text.BreakIterator
import kotlin.math.sin

internal class Letter {
    var x = 0f
    var y = 0f
    var rotation = 0f
    var scaleX = 1f
    var scaleY = 1f
    var alpha = 1f
    var tint = 0f

    // null рисует букву целиком, число заливает её снизу до этой доли
    var fill: Float? = null

    fun reset() {
        x = 0f
        y = 0f
        rotation = 0f
        scaleX = 1f
        scaleY = 1f
        alpha = 1f
        tint = 0f
        fill = null
    }
}

internal fun interface LetterMotion {
    fun Letter.move(index: Int, count: Int, time: Float)
}

internal class Lettering(
    lead: String?,
    main: String,
    private val color: Int,
    private val tintColor: Int,
    private val motion: LetterMotion,
    private val left: Float = 24f,
    mainSize: Float = 60f,
    maxWidth: Float = 312f
) {
    private companion object {
        const val LEAD_SIZE = 27f
        const val CAP_SHARE = 0.72f
        const val LINE_GAP = 9f
        const val EMPTY_ALPHA = 0.25f
    }

    private class Glyph(
        val text: String,
        val centerX: Float,
        val baseline: Float,
        val size: Float,
        val width: Float,
    )

    private val paint = textPaint(mainSize, color, CardFonts.condensed)
    private val clip = Path()
    private val letter = Letter()

    private val glyphs: List<Glyph>

    val bottom: Float

    init {
        val glyphs = ArrayList<Glyph>()
        var baseline = 0f

        if (lead != null) {
            baseline = LEAD_SIZE * CAP_SHARE
            glyphs.addAll(glyphsOf(lead, fit(lead, LEAD_SIZE, maxWidth), baseline))
            baseline += LINE_GAP
        }

        val size = fit(main, mainSize, maxWidth)

        baseline += size * CAP_SHARE
        glyphs.addAll(glyphsOf(main, size, baseline))

        this.glyphs = glyphs
        bottom = baseline
    }

    private fun fit(text: String, size: Float, maxWidth: Float): Float {
        paint.textSize = size

        return minOf(size, size * maxWidth / paint.measureText(text))
    }

    private fun glyphsOf(text: String, size: Float, baseline: Float): List<Glyph> {
        paint.textSize = size

        val widths = FloatArray(text.length)
        paint.getTextWidths(text, widths)

        var x = left

        return piecesOf(text).mapNotNull { range ->
            val piece = text.substring(range)
            val width = range.sumOf { widths[it].toDouble() }.toFloat()
            val centerX = x + width / 2
            x += width

            Glyph(piece, centerX, baseline, size, width)
                .takeIf { piece.isNotBlank() }
        }
    }

    // буквы арабского и иврита по отдельности теряют форму и порядок
    private fun piecesOf(text: String): List<IntRange> {
        if (Bidi.requiresBidi(text.toCharArray(), 0, text.length))
            return listOf(text.indices)

        val boundaries = BreakIterator.getCharacterInstance().apply { setText(text) }

        return generateSequence(boundaries.first()) {
            boundaries.next().takeIf { it != BreakIterator.DONE }
        }
            .zipWithNext { start, end -> start until end }
            .toList()
    }

    fun draw(canvas: Canvas, time: Float) =
        glyphs.forEachIndexed { index, glyph ->
            letter.reset()

            with(motion) { letter.move(index, glyphs.size, time) }

            if (letter.alpha <= 0f || letter.scaleX == 0f || letter.scaleY == 0f)
                return@forEachIndexed

            paint.textSize = glyph.size

            canvas.placed(
                glyph.centerX + letter.x,
                glyph.baseline + letter.y,
                letter.rotation,
                letter.scaleX,
                letter.scaleY
            ) { drawGlyph(canvas, glyph, time) }
        }

    private fun drawGlyph(canvas: Canvas, glyph: Glyph, time: Float) {
        val color =
            if (letter.tint > 0f)
                mix(color, tintColor, letter.tint.coerceAtMost(1f))
            else
                color

        val fill = letter.fill

        if (fill == null) {
            paint.color = withAlpha(color, letter.alpha)
            canvas.drawText(glyph.text, -glyph.width / 2, 0f, paint)
            return
        }

        paint.color = withAlpha(this.color, letter.alpha * EMPTY_ALPHA)
        canvas.drawText(glyph.text, -glyph.width / 2, 0f, paint)

        if (fill <= 0f)
            return

        val reach = glyph.size * 1.1f
        val level = glyph.size * 0.25f - reach * fill

        clip.rewind()
        clip.moveTo(-glyph.width, glyph.size)

        for (step in -4..4) {
            val x = glyph.width * step / 4
            clip.lineTo(x, level + sin((glyph.centerX + x) * 0.09f + time * 3f) * 2.4f)
        }

        clip.lineTo(glyph.width, glyph.size)
        clip.close()

        canvas.clipPath(clip)
        paint.color = withAlpha(color, letter.alpha)
        canvas.drawText(glyph.text, -glyph.width / 2, 0f, paint)
    }
}
