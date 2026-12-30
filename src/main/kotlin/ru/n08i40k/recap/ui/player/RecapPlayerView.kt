package ru.n08i40k.recap.ui.player

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.text.Layout
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import org.telegram.messenger.ImageReceiver
import org.telegram.messenger.LiteMode
import org.telegram.messenger.R
import ru.n08i40k.recap.core.palette.CardPalette
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.CardBackground
import ru.n08i40k.recap.ui.card.CardFonts
import ru.n08i40k.recap.ui.card.CardFrame
import ru.n08i40k.recap.ui.card.Easing
import ru.n08i40k.recap.ui.card.HapticBeat
import ru.n08i40k.recap.ui.card.IntroCard
import ru.n08i40k.recap.ui.card.RecapCard
import ru.n08i40k.recap.ui.card.Span
import ru.n08i40k.recap.ui.card.TextBlock
import ru.n08i40k.recap.ui.card.lerp
import ru.n08i40k.recap.ui.card.withAlpha
import ru.n08i40k.recap.util.dp
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

@SuppressLint("ViewConstructor")
internal class RecapPlayerView(
    context: Context,
    private var startPalette: CardPalette,
    private val options: PlayerOptions,
    private val onClose: () -> Unit,
    private val onShare: (RecapCard) -> Unit,
    private val onHide: (RecapCard) -> Unit,
    private val onStats: () -> Unit,
    private val onPaletteChanged: (CardPalette) -> Unit
) : View(context) {
    private companion object {
        const val MAX_FRAME_SECONDS = 0.05f
        const val TRANSITION_SECONDS = 0.3f
        const val MAX_TRANSITION_STEP_SECONDS = 0.02f
        const val DISMISS_SHARE = 0.18f
        const val DISMISS_VELOCITY = 1200f
        const val BACK_ZONE_SHARE = 0.33f
        const val STAGE_TOP_SHARE = 0.3f

        const val PEEL_MS = 640L
        const val PEEL_BACK_MS = 260L
        const val PEEL_SHARE = 0.3f
        const val CORNER_SIZE = 88
        const val CORNER_ZONE_X = 0.5f
        const val CORNER_ZONE_Y = 0.62f

        const val HEADER_SLOT_WIDTH = 42
        const val SHARE_SLOT = 1
        const val STATS_SLOT = 2
        const val MENU_SLOT = 3
    }

    class Header(
        val title: String,
        val subtitle: String,
        val bindAvatar: (ImageReceiver) -> Unit,
    )

    private val isMotionReduced =
        !ValueAnimator.areAnimatorsEnabled() || LiteMode.isPowerSaverApplied()

    private val tiltSensor = TiltSensor(context)
    private val haptics = BeatHaptics(context)

    private var pattern: Bitmap? = null
    private var cards: List<RecapCard> = emptyList()
    private var backgrounds: List<CardBackground> = emptyList()
    private var loadingBackground = CardBackground(startPalette, 0, null)
    private var previousBackground: CardBackground? = null

    private var header: Header? = null
    private var titleText: TextBlock? = null
    private var subtitleText: TextBlock? = null
    private val avatar = ImageReceiver(this).apply { setRoundRadius(dp(18)) }

    private var message: String = Strings.player_loading()
    private var isLoading = true
    private var loadingProgress = 0f

    private var index = 0
    private var time = 0f
    private var transition = 1f
    private var lastFrameAt = 0L

    private var insetTop = 0
    private var insetBottom = 0

    var isPaused = false
    private var isHeld = false
    private var isDragging = false
    private var downX = 0f
    private var downY = 0f
    private var dragY = 0f
    private var velocityTracker: VelocityTracker? = null

    private val pagePeel = PagePeel()
    private var peelAnimator: ValueAnimator? = null
    private var pulled: PointF? = null
    private var isPulling = false

    private var stageLeft = 0f
    private var stageTop = 0f
    private var stageScale = 1f
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private val shareIcon = context.getDrawable(R.drawable.msg_shareout)!!.mutate()
    private val statsIcon = context.getDrawable(R.drawable.msg_stats)!!.mutate()
    private val menuIcon = context.getDrawable(R.drawable.ic_ab_other)!!.mutate()

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    private val closePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2).toFloat()
        strokeCap = Paint.Cap.ROUND
    }

    private val palette: CardPalette
        get() = cards.getOrNull(index)?.palette ?: startPalette

    init {
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
        contentDescription = message
    }

    fun showProgress(progress: Float) {
        loadingProgress = progress
        invalidate()
    }

    fun showMessage(text: String) {
        isLoading = false
        message = text
        contentDescription = text
        invalidate()
    }

    fun showCards(
        cards: List<RecapCard>,
        header: Header,
        pattern: Bitmap?,
        firstIndex: Int = options.firstCard
    ) {
        val isFirstShow = this.cards.isEmpty()

        this.cards.forEach { it.detach() }
        this.cards = cards
        this.pattern = pattern
        this.header = header

        backgrounds = cards.mapIndexed { index, card ->
            CardBackground(card.palette, index * 3 % 8, pattern)
        }

        if (isAttachedToWindow)
            cards.forEach { it.attach(this) }

        header.bindAvatar(avatar)
        isLoading = false

        if (isFirstShow) {
            openCard(firstIndex.coerceIn(cards.indices), loadingBackground)
        } else {
            index = index.coerceAtMost(cards.lastIndex)
            onCardChanged()
        }
    }

    fun setStartPalette(palette: CardPalette) {
        startPalette = palette
        loadingBackground = CardBackground(palette, 0, pattern)
        invalidate()
    }

    private fun openCard(newIndex: Int, background: CardBackground) {
        peelAnimator?.cancel()
        peelAnimator = null
        pulled = null

        previousBackground = background
        index = newIndex
        time = 0f
        transition = 0f

        onCardChanged()
    }

    private fun onCardChanged() {
        titleText = null
        subtitleText = null
        contentDescription = cards[index].description

        onPaletteChanged(palette)
        invalidate()
    }

    private fun move(step: Int) {
        val target = index + step

        if (step > 0 && canPeel())
            peelAway()
        else if (target in cards.indices)
            openCard(target, backgrounds[index])
        else if (step < 0)
            openCard(index, backgrounds[index])
        else
            onClose()
    }

    private fun canPeel(): Boolean =
        cards.getOrNull(index) is IntroCard && index < cards.lastIndex

    private fun restingGrip(): PointF {
        val cardTime = options.frozenTime ?: time
        val shown = Easing.outCubic(Span(IntroCard.HINT_AT, 0.6f).at(cardTime))
        val size = dp(CORNER_SIZE) * shown * (1 + 0.12f * sin(cardTime * 3))

        return PointF(width - size, height - size * 0.86f)
    }

    private fun animateGrip(from: PointF, to: PointF, durationMs: Long, onEnd: () -> Unit) {
        peelAnimator?.cancel()

        peelAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs

            addUpdateListener {
                val progress = it.animatedValue as Float
                pulled = PointF(lerp(from.x, to.x, progress), lerp(from.y, to.y, progress))

                if (progress >= 1f) {
                    peelAnimator = null
                    pulled = null
                    onEnd()
                }
            }

            start()
        }
    }

    private fun peelAway() {
        if (peelAnimator != null)
            return

        haptics.play(HapticBeat(0f, 0.6f))

        animateGrip(pulled ?: restingGrip(), PointF(-width * 1.2f, -height * 1.2f), PEEL_MS) {
            openCard(index + 1, backgrounds[index])
            transition = 1f
        }
    }

    private fun releaseGrip(velocityX: Float) {
        val grip = pulled
            ?: return

        if (width - grip.x > width * PEEL_SHARE || velocityX < -DISMISS_VELOCITY)
            peelAway()
        else
            animateGrip(grip, restingGrip(), PEEL_BACK_MS) {}
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()

        avatar.onAttachedToWindow()
        cards.forEach { it.attach(this) }

        if (!isMotionReduced)
            tiltSensor.start()
    }

    override fun onDetachedFromWindow() {
        peelAnimator?.cancel()
        haptics.cancel()
        tiltSensor.stop()
        cards.forEach { it.detach() }
        avatar.onDetachedFromWindow()

        super.onDetachedFromWindow()
    }

    @Suppress("DEPRECATION")
    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        insetTop = insets.systemWindowInsetTop
        insetBottom = insets.systemWindowInsetBottom
        invalidate()

        return insets
    }

    override fun onDraw(canvas: Canvas) {
        advance()

        val dragProgress = (dragY / height).coerceIn(0f, 1f)

        canvas.save()
        canvas.translate(0f, dragY)
        canvas.scale(1 - dragProgress * 0.15f, 1 - dragProgress * 0.15f, width / 2f, 0f)

        if (cards.isEmpty())
            drawMessage(canvas)
        else
            drawCard(canvas)

        canvas.restore()

        postInvalidateOnAnimation()
    }

    private fun advance() {
        val now = SystemClock.uptimeMillis()
        val elapsed = ((now - lastFrameAt) / 1000f).coerceIn(0f, MAX_FRAME_SECONDS)
        lastFrameAt = now

        // первый показ карточки рисуется долго, без ограничения шага переход проскакивает
        val transitionStep = elapsed.coerceAtMost(MAX_TRANSITION_STEP_SECONDS)
        transition = (transition + transitionStep / TRANSITION_SECONDS).coerceAtMost(1f)

        val card = cards.getOrNull(index)

        if (card == null) {
            time += elapsed
            return
        }

        if (isPaused || isHeld || isDragging || peelAnimator != null || options.frozenTime != null)
            return

        val previousTime = time
        time += elapsed

        if (!isMotionReduced)
            card.hapticBeats
                .lastOrNull { it.time > previousTime && it.time <= time }
                ?.let(haptics::play)

        if (time >= card.duration && index < cards.lastIndex)
            move(1)
    }

    private fun drawCard(canvas: Canvas) {
        val card = cards[index]

        val cardTime = options.frozenTime
            ?: if (isMotionReduced) card.settledAt else time

        if (canPeel() && transition >= 1f)
            pagePeel.draw(
                canvas,
                width.toFloat(),
                height.toFloat(),
                pulled ?: restingGrip(),
                card.palette.accent,
                drawUnder = { drawPage(canvas, index + 1, 0f) },
                drawPage = { drawPage(canvas, index, cardTime) }
            )
        else
            drawPage(canvas, index, cardTime)

        drawBars(canvas, card)
        drawHeader(canvas)
    }

    private fun drawPage(canvas: Canvas, pageIndex: Int, cardTime: Float) {
        if (transition < 1f)
            previousBackground?.draw(canvas, width, height)

        backgrounds[pageIndex].draw(canvas, width, height, transition)

        val top = insetTop + dp(64).toFloat()
        val availableHeight = height - top - insetBottom
        val scale = minOf(
            width / RecapCard.STAGE_WIDTH,
            availableHeight / RecapCard.STAGE_HEIGHT
        )
        val stageHeight = RecapCard.STAGE_HEIGHT * scale

        stageTop = (top + (availableHeight - stageHeight) * STAGE_TOP_SHARE).roundToInt().toFloat()
        stageLeft = (width - RecapCard.STAGE_WIDTH * scale) / 2
        stageScale = scale

        canvas.save()
        canvas.translate(stageLeft, stageTop)
        canvas.scale(scale, scale)
        cards[pageIndex].draw(
            canvas,
            CardFrame(
                cardTime,
                tiltSensor.tilt,
                bottomBleed = (height - stageTop - stageHeight) / scale,
                sideBleed = (width / scale - RecapCard.STAGE_WIDTH) / 2,
                pixelScale = scale,
                bottomInset = insetBottom / scale,
                topBleed = stageTop / scale
            )
        )
        canvas.restore()
    }

    private fun drawBars(canvas: Canvas, card: RecapCard) {
        val gap = dp(4).toFloat()
        val side = dp(10).toFloat()
        val barHeight = dp(2.5f).toFloat()
        val top = insetTop + dp(8).toFloat()
        val barWidth = (width - side * 2 - gap * (cards.size - 1)) / cards.size

        for (bar in cards.indices) {
            val left = side + bar * (barWidth + gap)

            val progress = when {
                bar < index -> 1f
                bar > index -> 0f
                else -> (time / card.duration).coerceIn(0f, 1f)
            }

            fill.color = withAlpha(palette.text, 0.25f)
            canvas.drawRoundRect(left, top, left + barWidth, top + barHeight, barHeight, barHeight, fill)

            fill.color = palette.text
            canvas.drawRoundRect(
                left,
                top,
                left + barWidth * progress,
                top + barHeight,
                barHeight,
                barHeight,
                fill
            )
        }
    }

    private fun drawHeader(canvas: Canvas) {
        val header = header
            ?: return

        val top = insetTop + dp(18).toFloat()
        val textLeft = dp(56).toFloat()
        val textWidth = width - textLeft - dp(178)

        avatar.setImageCoords(dp(12).toFloat(), top, dp(36).toFloat(), dp(36).toFloat())
        avatar.draw(canvas)

        val title = titleText
            ?: headerText(header.title, 15f, palette.text, textWidth, isTitle = true)
                .also { titleText = it }

        val subtitle = subtitleText
            ?: headerText(header.subtitle, 13f, palette.secondaryText, textWidth, isTitle = false)
                .also { subtitleText = it }

        val textTop = top + (dp(36) - title.height - subtitle.height) / 2
        title.draw(canvas, textLeft, textTop)
        subtitle.draw(canvas, textLeft, textTop + title.height)

        drawClose(canvas, width - dp(26).toFloat(), top + dp(18))
        drawIcon(canvas, shareIcon, SHARE_SLOT, top + dp(18))
        drawIcon(canvas, statsIcon, STATS_SLOT, top + dp(18))

        if (cards[index].peerIds.isNotEmpty())
            drawIcon(canvas, menuIcon, MENU_SLOT, top + dp(18))
    }

    private fun drawIcon(canvas: Canvas, icon: Drawable, slot: Int, centerY: Float) {
        val centerX = width - dp(26) - slot * dp(HEADER_SLOT_WIDTH)
        val half = dp(12)

        icon.setTint(palette.text)
        icon.setBounds(
            centerX - half,
            centerY.toInt() - half,
            centerX + half,
            centerY.toInt() + half
        )
        icon.draw(canvas)
    }

    private fun headerText(
        value: String,
        size: Float,
        color: Int,
        width: Float,
        isTitle: Boolean
    ) = TextBlock(
        value,
        dp(size).toFloat(),
        color,
        width,
        if (isTitle) CardFonts.medium else CardFonts.regular,
        Layout.Alignment.ALIGN_NORMAL,
        maxLines = 1
    )

    private fun drawClose(canvas: Canvas, centerX: Float, centerY: Float) {
        val arm = dp(6.5f).toFloat()

        closePaint.color = palette.text
        canvas.drawLine(centerX - arm, centerY - arm, centerX + arm, centerY + arm, closePaint)
        canvas.drawLine(centerX + arm, centerY - arm, centerX - arm, centerY + arm, closePaint)
    }

    private fun drawMessage(canvas: Canvas) {
        loadingBackground.draw(canvas, width, height)

        val text = titleText
            ?: TextBlock(
                message,
                dp(20).toFloat(),
                startPalette.text,
                width - dp(64).toFloat(),
                CardFonts.medium
            )
                .also { titleText = it }

        drawClose(canvas, width - dp(26).toFloat(), insetTop + dp(36).toFloat())

        val centerY = height / 2f

        if (!isLoading) {
            text.draw(canvas, dp(32).toFloat(), centerY - text.height / 2)
            return
        }

        val barWidth = dp(200).toFloat()
        val left = (width - barWidth) / 2
        val barHeight = dp(4).toFloat()

        for (dot in 0..2) {
            fill.color = withAlpha(startPalette.accent, 0.35f + 0.65f * abs(sin(time * 5f - dot * 0.7f)))
            canvas.drawCircle(width / 2f + (dot - 1) * dp(18), centerY - dp(56), dp(5).toFloat(), fill)
        }

        text.draw(canvas, dp(32).toFloat(), centerY - dp(28))

        fill.color = withAlpha(startPalette.text, 0.2f)
        canvas.drawRoundRect(
            left,
            centerY + dp(16),
            left + barWidth,
            centerY + dp(16) + barHeight,
            barHeight,
            barHeight,
            fill
        )

        fill.color = startPalette.accent
        canvas.drawRoundRect(
            left,
            centerY + dp(16),
            left + barWidth * loadingProgress,
            centerY + dp(16) + barHeight,
            barHeight,
            barHeight,
            fill
        )
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val tracker = velocityTracker
            ?: VelocityTracker.obtain().also { velocityTracker = it }

        tracker.addMovement(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                isHeld = true
                downX = event.x
                downY = event.y
            }

            MotionEvent.ACTION_MOVE -> {
                val distance = event.y - downY

                if (startsPulling(event))
                    isPulling = true

                if (isPulling)
                    pulled = PointF(minOf(event.x, width - 1f), minOf(event.y, height - 1f))
                else if (!isDragging && distance > touchSlop && distance > abs(event.x - downX))
                    isDragging = true

                if (isDragging)
                    dragY = distance.coerceAtLeast(0f)
            }

            MotionEvent.ACTION_UP -> {
                tracker.computeCurrentVelocity(1000)

                if (isPulling)
                    releaseGrip(tracker.xVelocity)
                else
                    onReleased(event, tracker.yVelocity)

                finishTouch()
            }

            MotionEvent.ACTION_CANCEL -> {
                releaseGrip(0f)
                settleDrag()
                finishTouch()
            }
        }

        return true
    }

    private fun startsPulling(event: MotionEvent): Boolean =
        canPeel()
                && peelAnimator == null
                && !isDragging
                && downX > width * CORNER_ZONE_X
                && downY > height * CORNER_ZONE_Y
                && hypot(event.x - downX, event.y - downY) > touchSlop

    private fun finishTouch() {
        isHeld = false
        isPulling = false
        isDragging = false
        velocityTracker?.recycle()
        velocityTracker = null
    }

    private fun onReleased(event: MotionEvent, velocityY: Float) {
        if (isDragging) {
            if (dragY > height * DISMISS_SHARE || velocityY > DISMISS_VELOCITY)
                onClose()
            else
                settleDrag()

            return
        }

        val slot = headerSlotAt(event.x, event.y)

        if (slot == 0) {
            onClose()
            return
        }

        val card = cards.getOrNull(index)
            ?: return

        if (slot == SHARE_SLOT) {
            onShare(card)
            return
        }

        if (slot == STATS_SLOT) {
            onStats()
            return
        }

        if (slot == MENU_SLOT && card.peerIds.isNotEmpty()) {
            onHide(card)
            return
        }

        val shift = event.x - downX

        if (abs(shift) > touchSlop * 2) {
            move(if (shift < 0) 1 else -1)
            return
        }

        val isTap = event.eventTime - event.downTime < ViewConfiguration.getLongPressTimeout()

        if (!isTap)
            return

        val stageX = (event.x - stageLeft) / stageScale
        val stageY = (event.y - stageTop) / stageScale

        if (card.onTap(stageX, stageY, if (isMotionReduced) card.settledAt else time))
            return

        if (event.x < width * BACK_ZONE_SHARE)
            move(-1)
        else if (index < cards.lastIndex)
            move(1)
    }

    private fun headerSlotAt(x: Float, y: Float): Int? {
        if (y > insetTop + dp(64))
            return null

        return ((width - dp(5) - x) / dp(HEADER_SLOT_WIDTH)).toInt()
            .takeIf { it <= MENU_SLOT }
    }

    private fun settleDrag() {
        ValueAnimator.ofFloat(dragY, 0f).apply {
            duration = 180
            addUpdateListener { dragY = it.animatedValue as Float }
            start()
        }
    }
}