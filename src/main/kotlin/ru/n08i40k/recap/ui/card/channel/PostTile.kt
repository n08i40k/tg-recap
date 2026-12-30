package ru.n08i40k.recap.ui.card.channel

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.Layout
import android.view.View
import ru.n08i40k.recap.ui.card.BLACK
import ru.n08i40k.recap.ui.card.CardEnvironment
import ru.n08i40k.recap.ui.card.CardFonts
import ru.n08i40k.recap.ui.card.CardImage
import ru.n08i40k.recap.ui.card.Label
import ru.n08i40k.recap.ui.card.Pen
import ru.n08i40k.recap.ui.card.TextBlock
import ru.n08i40k.recap.ui.card.WHITE
import ru.n08i40k.recap.ui.card.cardImageReceiver
import ru.n08i40k.recap.ui.card.isDrawable
import ru.n08i40k.recap.ui.card.placed

internal class PostImage(
    private val environment: CardEnvironment,
    private val picture: PostPicture
) : CardImage {
    private val receiver = cardImageReceiver()

    override val isReady: Boolean
        get() = receiver.isDrawable

    override fun attach(view: View) {
        receiver.setCurrentAccount(environment.accountId)
        receiver.setParentView(view)
        picture.bind(receiver)
        receiver.onAttachedToWindow()
    }

    override fun detach() = receiver.onDetachedFromWindow()

    fun draw(canvas: Canvas, left: Float, top: Float, width: Float, height: Float, alpha: Float = 1f) {
        receiver.alpha = alpha
        receiver.setImageCoords(left, top, width, height)
        receiver.draw(canvas)
    }
}

internal class PostTile(
    environment: CardEnvironment,
    preview: PostPreview?,
    fallback: String,
    val width: Float,
    val height: Float,
    private val paper: Int,
    ink: Int,
    private val placeholder: Int,
    textSize: Float = 12f
) {
    private companion object {
        const val PADDING = 8f
        const val CORNER = 10f
        const val PICTURE_SHARE = 0.62f
        const val LINE_SHARE = 1.36f
        const val TEXT_ONLY_SCALE = 1.2f
        const val SHADOW_LAYERS = 4
    }

    val image = preview?.picture?.let { PostImage(environment, it) }

    private val text = preview?.text?.ifEmpty { null } ?: fallback

    private val pictureHeight = when {
        image == null -> 0f
        text.isEmpty() -> height
        else -> height * PICTURE_SHARE
    }

    private val bodySize = if (image == null) textSize * TEXT_ONLY_SCALE else textSize

    private val body = TextBlock(
        text,
        bodySize,
        ink,
        width - PADDING * 2,
        alignment = Layout.Alignment.ALIGN_NORMAL,
        maxLines = ((height - pictureHeight - PADDING * 2) / (bodySize * LINE_SHARE)).toInt().coerceAtLeast(1)
    )

    private val videoLength = preview?.videoSeconds
        ?.takeIf { image != null && it > 0 }
        ?.let { Label("%d:%02d".format(it / 60, it % 60), 11f, WHITE, align = Paint.Align.CENTER) }

    private val outline = Path().apply {
        addRoundRect(
            RectF(-width / 2, -height / 2, width / 2, height / 2),
            CORNER,
            CORNER,
            Path.Direction.CW
        )
    }

    private val playIcon = Path().apply {
        moveTo(7f, 0f)
        lineTo(-4f, -7f)
        lineTo(-4f, 7f)
        close()
    }

    fun draw(
        canvas: Canvas,
        pen: Pen,
        centerX: Float,
        centerY: Float,
        rotation: Float = 0f,
        scale: Float = 1f,
        lift: Float = 0f
    ) {
        if (scale <= 0f)
            return

        canvas.placed(centerX, centerY, rotation, scale) {
            for (layer in 1..SHADOW_LAYERS) {
                val spread = layer * (1f + lift * 4f)

                pen.box(
                    canvas,
                    -width / 2 - spread,
                    -height / 2 - spread + 2f + lift * 14f,
                    width + spread * 2,
                    height + spread * 2,
                    CORNER + spread,
                    BLACK,
                    0.07f
                )
            }

            canvas.save()
            canvas.clipPath(outline)
            pen.box(canvas, -width / 2, -height / 2, width, height, 0f, paper)

            if (image != null)
                drawPicture(canvas, pen, image)

            canvas.restore()

            if (text.isNotEmpty())
                body.draw(canvas, -width / 2 + PADDING, -height / 2 + pictureHeight + PADDING)
        }
    }

    private fun drawPicture(canvas: Canvas, pen: Pen, image: PostImage) {
        pen.box(canvas, -width / 2, -height / 2, width, pictureHeight, 0f, placeholder)

        canvas.save()
        canvas.clipRect(-width / 2, -height / 2, width / 2, -height / 2 + pictureHeight)
        image.draw(canvas, -width / 2, -height / 2, width, pictureHeight)
        canvas.restore()

        if (videoLength == null)
            return

        canvas.placed(0f, -height / 2 + pictureHeight / 2) {
            pen.circle(canvas, 0f, 0f, 14f, BLACK, 0.5f)
            pen.shape(canvas, playIcon, WHITE)
        }

        pen.box(canvas, -width / 2 + 7f, -height / 2 + 7f, 34f, 15f, 7.5f, BLACK, 0.5f)
        videoLength.draw(canvas, -width / 2 + 24f, -height / 2 + 18.5f)
    }
}

internal class PollTile(
    private val poll: PollPreview,
    private val width: Float,
    private val height: Float,
    private val paper: Int,
    ink: Int,
    private val accent: Int
) {
    private companion object {
        const val PADDING = 9f
        const val SHOWN_ANSWERS = 2
        const val ANSWER_STEP = 28f
    }

    private val question = Label(poll.question, 12f, ink, CardFonts.medium, maxWidth = width - PADDING * 2)

    private val answers = poll.answers
        .sortedByDescending { it.second }
        .take(SHOWN_ANSWERS)
        .map { (text, share) -> Label(text, 11f, ink, CardFonts.regular, maxWidth = width - PADDING * 2) to share }

    fun draw(canvas: Canvas, pen: Pen, x: Float, y: Float, rotation: Float, scale: Float, progress: Float) {
        if (scale <= 0f)
            return

        canvas.placed(x, y, rotation, scale) {
            for (layer in 1..3)
                pen.box(
                    canvas,
                    -width / 2 - layer,
                    -height / 2 - layer + 2f,
                    width + layer * 2,
                    height + layer * 2,
                    10f + layer,
                    BLACK,
                    0.07f
                )

            pen.box(canvas, -width / 2, -height / 2, width, height, 10f, paper)
            question.draw(canvas, -width / 2 + PADDING, -height / 2 + 21f)

            answers.forEachIndexed { index, (label, share) ->
                val top = -height / 2 + 42f + index * ANSWER_STEP

                label.draw(canvas, -width / 2 + PADDING, top)
                pen.box(canvas, -width / 2 + PADDING, top + 5f, (width - PADDING * 2) * share * progress, 6f, 3f, accent)
            }
        }
    }
}
