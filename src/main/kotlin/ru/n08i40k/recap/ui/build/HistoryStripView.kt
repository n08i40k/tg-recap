package ru.n08i40k.recap.ui.build

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import org.telegram.ui.ActionBar.Theme
import ru.n08i40k.recap.ui.card.Easing
import ru.n08i40k.recap.ui.card.lerp
import ru.n08i40k.recap.ui.card.mix
import ru.n08i40k.recap.ui.card.scatter
import ru.n08i40k.recap.util.dp

internal enum class HistoryScope {
    RECENT,
    OWN,
    ALL,
}

internal class HistoryStripView(context: Context, private val seed: Int) : View(context) {
    private companion object {
        const val BARS = 46
        const val RECENT_BARS = 7
        const val OWN_SHARE = 0.45f
        const val GAP_SHARE = 0.42f
        const val UNLIT_HEIGHT = 0.6f
        const val UNLIT_TINT = 0.13f
        const val INCOMING_TINT = 0.45f

        const val WAVE_MS = 520L
        const val WAVE_SHARE = 0.55f
    }

    private val from = FloatArray(BARS)
    private val to = FloatArray(BARS)
    private val shown = FloatArray(BARS)
    private var animator: ValueAnimator? = null

    private val background = Theme.getColor(Theme.key_dialogBackground)
    private val accent = Theme.getColor(Theme.key_featuredStickers_addButton)
    private val incoming = mix(background, accent, INCOMING_TINT)
    private val unlit = mix(background, Theme.getColor(Theme.key_dialogTextBlack), UNLIT_TINT)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun isOwn(bar: Int): Boolean =
        scatter(seed + bar) < OWN_SHARE

    fun setScope(scope: HistoryScope, isAnimated: Boolean) =
        light(isAnimated) { bar ->
            val isLit = scope == HistoryScope.ALL
                    || bar >= BARS - RECENT_BARS
                    || scope == HistoryScope.OWN && isOwn(bar)

            if (isLit)
                1f
            else
                0f
        }

    fun setProgress(fraction: Float, isAnimated: Boolean) =
        light(isAnimated) { bar -> (fraction * BARS - bar).coerceIn(0f, 1f) }

    private fun light(isAnimated: Boolean, levelOf: (Int) -> Float) {
        animator?.cancel()

        for (bar in 0 until BARS) {
            from[bar] = shown[bar]
            to[bar] = levelOf(bar)
        }

        if (!isAnimated || !isAttachedToWindow) {
            to.copyInto(shown)
            invalidate()

            return
        }

        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = WAVE_MS
            interpolator = null

            addUpdateListener {
                val progress = it.animatedValue as Float

                for (bar in 0 until BARS) {
                    val delay = bar / BARS.toFloat() * WAVE_SHARE
                    val own = ((progress - delay) / (1 - WAVE_SHARE)).coerceIn(0f, 1f)

                    shown[bar] = lerp(from[bar], to[bar], Easing.outCubic(own))
                }

                invalidate()
            }

            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        to.copyInto(shown)

        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val step = width / (BARS - GAP_SHARE)
        val barWidth = step * (1 - GAP_SHARE)
        val middle = height / 2f
        val gap = dp(1).toFloat()

        for (bar in 0 until BARS) {
            val level = shown[bar]
            val isOwn = isOwn(bar)
            val fullLength = (middle - gap) * (0.35f + 0.65f * scatter(seed * 3 + bar + 500))
            val length = maxOf(fullLength * lerp(UNLIT_HEIGHT, 1f, level), barWidth)
            val left = bar * step
            val top = if (isOwn) middle + gap else middle - gap - length

            paint.color = mix(unlit, if (isOwn) accent else incoming, level)
            canvas.drawRoundRect(
                left,
                top,
                left + barWidth,
                top + length,
                barWidth / 2,
                barWidth / 2,
                paint
            )
        }
    }
}
