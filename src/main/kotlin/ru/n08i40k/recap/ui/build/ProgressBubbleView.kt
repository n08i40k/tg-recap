package ru.n08i40k.recap.ui.build

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewOutlineProvider
import android.view.animation.OvershootInterpolator
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.R
import org.telegram.messenger.SharedConfig
import org.telegram.ui.ActionBar.Theme
import ru.n08i40k.recap.download.DownloadState
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.withAlpha
import ru.n08i40k.recap.util.dp
import kotlin.math.abs
import kotlin.math.hypot

@SuppressLint("ViewConstructor")
internal class ProgressBubbleView(
    context: Context,
    private val onTap: () -> Unit,
    private val onThrownAway: () -> Unit
) : View(context) {
    companion object {
        const val SIZE = 58

        private const val EDGE_MARGIN = 10
        private const val START_HEIGHT_SHARE = 0.62f
        private const val MIN_ARC = 8f
        private const val WAITING_ARC = 80f
        private const val WAITING_TURN_MS = 1100L
        private const val SMOOTHING = 0.14f
        private const val LOCK_CHECK_MS = 500L
        private const val SNAP_MS = 260L

        private var lastX: Float? = null
        private var lastY: Float? = null
    }

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(4).toFloat()
        strokeCap = Paint.Cap.ROUND
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = dp(14).toFloat()
        typeface = AndroidUtilities.bold()
    }

    private val doneIcon = context.getDrawable(R.drawable.msg_check_s)!!.mutate()
    private val ringBounds = RectF()
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private var state: DownloadState = DownloadState.Idle
    private var shownFraction = 0f

    private var downX = 0f
    private var downY = 0f
    private var grabX = 0f
    private var grabY = 0f
    private var isDragging = false

    init {
        elevation = dp(6).toFloat()

        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) =
                outline.setOval(0, 0, view.width, view.height)
        }

        setOnClickListener { onTap() }
    }

    fun show(state: DownloadState) {
        this.state = state

        contentDescription = when (state) {
            is DownloadState.Finished -> Strings.build_done()
            is DownloadState.Failed -> Strings.build_failed()
            is DownloadState.Running -> Strings.build_bubble((state.progress.fraction * 100).toInt())
            DownloadState.Idle -> null
        }

        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()

        scaleX = 0f
        scaleY = 0f

        // у только что созданного окна ещё нет размеров
        post(::appear)
    }

    private fun appear() {
        val container = parent as? View
            ?: return

        translationX = lastX ?: (container.width - width - dp(EDGE_MARGIN)).toFloat()
        translationY = lastY ?: (container.height * START_HEIGHT_SHARE)

        animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(SNAP_MS)
            .setInterpolator(OvershootInterpolator())
            .start()
    }

    override fun onDraw(canvas: Canvas) {
        // экран пароля лежит в том же окне под кружком
        if (SharedConfig.appLocked) {
            postInvalidateDelayed(LOCK_CHECK_MS)
            return
        }

        val center = width / 2f
        val accent = Theme.getColor(Theme.key_featuredStickers_addButton)
        val textColor = Theme.getColor(Theme.key_dialogTextBlack)
        val isFinished = state is DownloadState.Finished

        fillPaint.color = if (isFinished) accent else Theme.getColor(Theme.key_dialogBackground)
        canvas.drawCircle(center, center, center, fillPaint)

        when (val state = state) {
            is DownloadState.Running -> {
                val progress = state.progress
                val isWaiting = progress.totalChats == 0

                drawRing(canvas, accent, progress.fraction, isWaiting)

                if (progress.isPaused)
                    drawPause(canvas, textColor)
                else if (!isWaiting)
                    drawText(canvas, "${(progress.fraction * 100).toInt()}%", textColor)
            }

            is DownloadState.Failed -> {
                ringPaint.color = Theme.getColor(Theme.key_text_RedRegular)
                placeRing()
                canvas.drawOval(ringBounds, ringPaint)
                drawText(canvas, "!", textColor)
            }

            is DownloadState.Finished -> drawDone(canvas)
            DownloadState.Idle -> Unit
        }

        postInvalidateDelayed(LOCK_CHECK_MS)
    }

    private fun placeRing() {
        val inset = dp(5).toFloat()

        ringBounds.set(inset, inset, width - inset, height - inset)
    }

    private fun drawRing(canvas: Canvas, accent: Int, fraction: Float, isWaiting: Boolean) {
        placeRing()
        ringPaint.color = withAlpha(accent, 0.2f)
        canvas.drawOval(ringBounds, ringPaint)
        ringPaint.color = accent

        if (isWaiting) {
            val turn = SystemClock.uptimeMillis() % WAITING_TURN_MS * 360f / WAITING_TURN_MS

            canvas.drawArc(ringBounds, turn, WAITING_ARC, false, ringPaint)
            postInvalidateOnAnimation()
            return
        }

        // новый этап начинается с нуля
        if (fraction < shownFraction)
            shownFraction = fraction

        shownFraction += (fraction - shownFraction) * SMOOTHING
        canvas.drawArc(ringBounds, -90f, maxOf(MIN_ARC, shownFraction * 360), false, ringPaint)

        if (abs(fraction - shownFraction) > 0.002f)
            postInvalidateOnAnimation()
    }

    private fun drawText(canvas: Canvas, text: String, color: Int) {
        textPaint.color = color
        canvas.drawText(text, width / 2f, height / 2f - (textPaint.ascent() + textPaint.descent()) / 2, textPaint)
    }

    private fun drawPause(canvas: Canvas, color: Int) {
        val center = width / 2f
        val offset = dp(4).toFloat()
        val halfWidth = dp(2).toFloat()
        val halfHeight = dp(7).toFloat()

        fillPaint.color = color

        for (x in listOf(center - offset, center + offset))
            canvas.drawRoundRect(
                x - halfWidth,
                center - halfHeight,
                x + halfWidth,
                center + halfHeight,
                halfWidth,
                halfWidth,
                fillPaint
            )
    }

    private fun drawDone(canvas: Canvas) {
        val halfSize = dp(15)
        val center = width / 2

        doneIcon.colorFilter = PorterDuffColorFilter(
            Theme.getColor(Theme.key_featuredStickers_buttonText),
            PorterDuff.Mode.SRC_IN
        )
        doneIcon.setBounds(center - halfSize, center - halfSize, center + halfSize, center + halfSize)
        doneIcon.draw(canvas)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (SharedConfig.appLocked)
            return false

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                animate().cancel()
                scaleX = 1f
                scaleY = 1f
                downX = event.rawX
                downY = event.rawY
                grabX = event.rawX - translationX
                grabY = event.rawY - translationY
                isDragging = false
            }

            MotionEvent.ACTION_MOVE -> {
                if (!isDragging && hypot(event.rawX - downX, event.rawY - downY) > touchSlop)
                    isDragging = true

                if (isDragging) {
                    translationX = event.rawX - grabX
                    translationY = event.rawY - grabY
                }
            }

            MotionEvent.ACTION_UP ->
                if (isDragging)
                    settle()
                else
                    performClick()

            MotionEvent.ACTION_CANCEL -> settle()
        }

        return true
    }

    private fun settle() {
        val container = parent as? View
            ?: return

        val center = translationX + width / 2f

        if (center < 0 || center > container.width) {
            onThrownAway()
            return
        }

        val margin = dp(EDGE_MARGIN).toFloat()
        val rightEdge = container.width - width - margin
        val x = if (center < container.width / 2f) margin else rightEdge

        val y = translationY.coerceIn(
            AndroidUtilities.statusBarHeight + margin,
            container.height - height - margin - AndroidUtilities.navigationBarHeight
        )

        lastX = x
        lastY = y

        animate()
            .translationX(x)
            .translationY(y)
            .setDuration(SNAP_MS)
            .setInterpolator(OvershootInterpolator(1f))
            .start()
    }
}
