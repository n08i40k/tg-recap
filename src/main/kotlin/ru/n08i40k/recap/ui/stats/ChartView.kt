package ru.n08i40k.recap.ui.stats

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import org.telegram.messenger.AndroidUtilities
import ru.n08i40k.recap.util.dp

internal abstract class ChartView(
    context: Context,
    private val heightDp: Int
) : View(context) {
    protected val colors = StatsColors()
    protected val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    protected val selectionPaint = paint(15f, colors.text, Paint.Align.LEFT)
        .apply { typeface = AndroidUtilities.bold() }

    protected val side = dp(21).toFloat()
    protected val plotTop = dp(38).toFloat()

    protected fun paint(size: Float, color: Int, align: Paint.Align) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = AndroidUtilities.dpf2(size)
            this.color = color
            textAlign = align
        }

    protected abstract fun select(x: Float, y: Float)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(heightDp))

    protected fun drawSelection(canvas: Canvas, text: String) =
        canvas.drawText(text, side, dp(22).toFloat(), selectionPaint)

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            select(event.x, event.y)
            invalidate()
        }

        return true
    }
}
