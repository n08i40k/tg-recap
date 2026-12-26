package ru.n08i40k.recap.ui.stats

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ImageReceiver
import org.telegram.ui.ActionBar.Theme
import ru.n08i40k.recap.ui.card.PeerDirectory
import ru.n08i40k.recap.ui.card.RowIcon
import ru.n08i40k.recap.ui.card.bind
import ru.n08i40k.recap.util.dp

@SuppressLint("ViewConstructor")
internal class StatsRowView(
    context: Context,
    private val row: StatsItem.Row,
    accountId: Int,
    peers: PeerDirectory,
    onClick: (StatsTarget) -> Unit
) : View(context) {
    private companion object {
        const val ICON_SIZE = 36
        const val EMOJI_SIZE = 30
        const val SIDE = 21
        const val MAX_VALUE_SHARE = 0.6f
    }

    private val colors = StatsColors()
    private val iconSize = if (row.icon is RowIcon.Peer) ICON_SIZE else EMOJI_SIZE

    private val receiver = row.icon?.let { icon ->
        ImageReceiver(this).apply {
            if (icon is RowIcon.Peer)
                setRoundRadius(dp(ICON_SIZE / 2))

            setCurrentAccount(accountId)
            icon.bind(accountId, peers, this, iconSize, dp(14), colors.text)
        }
    }

    private val titlePaint = paint(16f, colors.text)
    private val valuePaint = paint(16f, colors.secondaryText)
    private val subtitlePaint = paint(13f, colors.secondaryText)
    private val emojiPaint = paint(26f, colors.text).apply { textAlign = Paint.Align.CENTER }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        contentDescription = listOfNotNull(
            (row.icon as? RowIcon.Emoji)?.emoji,
            row.title.ifEmpty { null },
            row.value,
            row.subtitle
        ).joinToString()

        row.target?.let { target ->
            background = Theme.getSelectorDrawable(false)
            setOnClickListener { onClick(target) }
        }
    }

    private fun paint(size: Float, color: Int) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = AndroidUtilities.dpf2(size)
            this.color = color
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val height =
            if (row.subtitle != null || row.icon != null)
                58
            else
                48

        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(height))
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        receiver?.onAttachedToWindow()
    }

    override fun onDetachedFromWindow() {
        receiver?.onDetachedFromWindow()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val side = dp(SIDE).toFloat()
        val textLeft = if (row.icon == null) side else side + dp(ICON_SIZE + 14)
        val right = width - side

        drawIcon(canvas, side + dp(ICON_SIZE) / 2f)

        val value = ellipsize(row.value, valuePaint, (right - textLeft) * MAX_VALUE_SHARE)
        val valueWidth = valuePaint.measureText(value, 0, value.length)
        val title = ellipsize(row.title, titlePaint, right - textLeft - valueWidth - dp(12))

        val bar = row.share?.takeIf { it > 0f }
        val hasSecondLine = row.subtitle != null || bar != null
        val baseline = height / 2f + dp(if (hasSecondLine) -3 else 6)

        canvas.drawText(title, 0, title.length, textLeft, baseline, titlePaint)
        canvas.drawText(value, 0, value.length, right - valueWidth, baseline, valuePaint)

        if (row.subtitle != null) {
            val subtitle = ellipsize(row.subtitle, subtitlePaint, right - textLeft)
            canvas.drawText(subtitle, 0, subtitle.length, textLeft, baseline + dp(19), subtitlePaint)
        } else if (bar != null) {
            drawBar(canvas, textLeft, right, baseline + dp(10), bar)
        }
    }

    private fun drawIcon(canvas: Canvas, centerX: Float) {
        val receiver = receiver
            ?: return

        if (row.icon is RowIcon.Emoji && !receiver.hasImageLoaded()) {
            canvas.drawText(row.icon.emoji, centerX, height / 2f + dp(9), emojiPaint)
            return
        }

        val size = dp(iconSize).toFloat()
        receiver.setImageCoords(centerX - size / 2, (height - size) / 2, size, size)
        receiver.draw(canvas)
    }

    private fun drawBar(canvas: Canvas, left: Float, right: Float, top: Float, share: Float) {
        val thickness = dp(4).toFloat()

        fill.color = colors.track
        canvas.drawRoundRect(left, top, right, top + thickness, thickness, thickness, fill)

        fill.color = colors.mark
        val end = left + ((right - left) * share).coerceAtLeast(thickness)
        canvas.drawRoundRect(left, top, end, top + thickness, thickness, thickness, fill)
    }

    private fun ellipsize(text: String, paint: TextPaint, width: Float): CharSequence =
        TextUtils.ellipsize(text, paint, width, TextUtils.TruncateAt.END)
}
