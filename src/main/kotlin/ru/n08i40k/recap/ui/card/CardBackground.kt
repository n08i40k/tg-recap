package ru.n08i40k.recap.ui.card

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import androidx.annotation.WorkerThread
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.R
import org.telegram.messenger.SvgHelper
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.MotionBackgroundDrawable
import ru.n08i40k.recap.core.palette.CardPalette

internal class CardBackground(
    palette: CardPalette,
    phase: Int,
    private val pattern: Bitmap?
) {
    companion object {
        private const val PATTERN_ALPHA_DARK = 0.07f
        private const val PATTERN_ALPHA_LIGHT = 0.09f

        @WorkerThread
        fun loadPattern(): Bitmap? =
            (Theme.getCachedWallpaperNonBlocking() as? MotionBackgroundDrawable)
                ?.patternBitmap
                ?: SvgHelper.getBitmap(
                    R.raw.default_pattern,
                    AndroidUtilities.displaySize.x,
                    AndroidUtilities.displaySize.y,
                    0xFF000000.toInt()
                )
    }

    private val gradient = palette.gradient.let {
        MotionBackgroundDrawable(it[0], it[1], it[2], it[3], false)
            .apply { setPhase(phase) }
    }

    private val isPlain = palette.isPlain
    private val gradientPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val patternAlpha = if (palette.isDark) PATTERN_ALPHA_DARK else PATTERN_ALPHA_LIGHT

    private val patternPaint = Paint(Paint.FILTER_BITMAP_FLAG)
        .apply { colorFilter = PorterDuffColorFilter(palette.accent, PorterDuff.Mode.SRC_IN) }

    private val bounds = Rect()

    fun draw(canvas: Canvas, width: Int, height: Int, alpha: Float = 1f) {
        bounds.set(0, 0, width, height)
        gradientPaint.alpha = (alpha * 255).toInt()
        canvas.drawBitmap(gradient.bitmap, null, bounds, gradientPaint)

        // клиент освобождает узор при смене обоев
        val pattern = pattern?.takeIf { !it.isRecycled && !isPlain }
            ?: return

        val scale = maxOf(width / pattern.width.toFloat(), height / pattern.height.toFloat())

        patternPaint.alpha = (alpha * patternAlpha * 255).toInt()

        canvas.save()
        canvas.scale(scale, scale)
        canvas.drawBitmap(pattern, 0f, 0f, patternPaint)
        canvas.restore()
    }
}