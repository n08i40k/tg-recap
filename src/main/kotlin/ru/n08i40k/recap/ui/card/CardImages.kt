package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import org.telegram.messenger.ImageReceiver
import org.telegram.tgnet.TLRPC
import ru.n08i40k.recap.util.dp

internal interface CardImage {
    val isReady: Boolean

    fun attach(view: View)

    fun detach()
}

internal fun cardImageReceiver() =
    ImageReceiver().apply {
        // снимок карточки — один кадр, проявиться картинка не успеет
        setCrossfadeDuration(0)
    }

// у загруженной анимации первый кадр появляется позже
internal val ImageReceiver.isDrawable: Boolean
    get() = hasImageLoaded()
            && lottieAnimation?.hasBitmap() != false
            && animation?.hasBitmap() != false

internal class PeerImage(
    private val environment: CardEnvironment,
    private val chatId: Long?,
    private val size: Float,
    private val isRound: Boolean = true
) : CardImage {
    private companion object {
        // клиент сам растягивает буквы вместе с аватаркой
        const val LETTERS_SIZE = 20

        // маленькое фото клиента 160 px, крупнее оно мылится
        const val MAX_SMALL_PHOTO_SIZE = 54f
    }

    private val receiver = cardImageReceiver()
    private val isLarge = size > MAX_SMALL_PHOTO_SIZE
    private val circle = Path().apply { addCircle(0f, 0f, size / 2, Path.Direction.CW) }

    private val hasOnlyLetters: Boolean
        get() = receiver.hasStaticThumb() && receiver.imageLocation == null

    override val isReady: Boolean
        get() = receiver.isDrawable || hasOnlyLetters

    override fun attach(view: View) {
        receiver.setCurrentAccount(environment.accountId)
        receiver.setParentView(view)

        if (chatId != null)
            environment.peers.bindAvatar(chatId, receiver, dp(LETTERS_SIZE), isLarge)
        else
            environment.peers.bindSelf(receiver, dp(LETTERS_SIZE), isLarge)

        receiver.onAttachedToWindow()
    }

    override fun detach() = receiver.onDetachedFromWindow()

    fun draw(
        canvas: Canvas,
        centerX: Float,
        centerY: Float,
        scale: Float = 1f,
        rotation: Float = 0f,
        alpha: Float = 1f
    ) {
        if (scale <= 0f || alpha <= 0f)
            return

        canvas.placed(centerX, centerY, rotation, scale) {
            // буквы вместо фото клиент рисует квадратом
            if (isRound)
                canvas.clipPath(circle)

            receiver.alpha = alpha.coerceAtMost(1f)
            receiver.setImageCoords(-size / 2, -size / 2, size, size)
            receiver.draw(canvas)
        }
    }
}

internal class GiftImage(
    private val environment: CardEnvironment,
    private val document: TLRPC.Document,
    private val size: Float
) : CardImage {
    private companion object {
        const val DETAIL = 1.4f
        const val MAX_SIZE_DP = 180f
    }

    private val receiver = cardImageReceiver()

    override val isReady: Boolean
        get() = receiver.isDrawable

    override fun attach(view: View) {
        receiver.setCurrentAccount(environment.accountId)
        receiver.setParentView(view)
        EmojiAnimation.setDocument(receiver, document, minOf(size * DETAIL, MAX_SIZE_DP).toInt())
        receiver.onAttachedToWindow()
    }

    override fun detach() = receiver.onDetachedFromWindow()

    fun draw(canvas: Canvas, centerX: Float, centerY: Float, scale: Float = 1f, rotation: Float = 0f) {
        if (scale <= 0f)
            return

        canvas.placed(centerX, centerY, rotation, scale) {
            receiver.setImageCoords(-size / 2, -size / 2, size, size)
            receiver.draw(canvas)
        }
    }
}

internal class EmojiImage(
    private val environment: CardEnvironment,
    private val icon: RowIcon,
    val size: Float,
    private val textColor: Int
) : CardImage {
    private companion object {
        const val DETAIL = 1.4f
        const val MAX_SIZE_DP = 180f
        const val GLYPH_SHARE = 0.76f
    }

    private val receiver = cardImageReceiver()

    private val paint = textPaint(size * GLYPH_SHARE, textColor, CardFonts.regular)
        .apply { textAlign = Paint.Align.CENTER }

    override val isReady: Boolean
        get() = receiver.isDrawable || (icon is RowIcon.Emoji && receiver.imageLocation == null)

    override fun attach(view: View) {
        receiver.setCurrentAccount(environment.accountId)
        receiver.setParentView(view)

        icon.bind(
            environment.accountId,
            environment.peers,
            receiver,
            minOf(size * DETAIL, MAX_SIZE_DP).toInt(),
            size.toInt(),
            textColor
        )

        receiver.onAttachedToWindow()
    }

    override fun detach() = receiver.onDetachedFromWindow()

    fun draw(
        canvas: Canvas,
        centerX: Float,
        centerY: Float,
        scale: Float = 1f,
        rotation: Float = 0f,
        alpha: Float = 1f
    ) {
        if (scale <= 0f || alpha <= 0f)
            return

        canvas.placed(centerX, centerY, rotation, scale) {
            if (icon is RowIcon.Emoji && !receiver.isDrawable) {
                paint.color = withAlpha(textColor, alpha)
                canvas.drawText(icon.emoji, 0f, size * 0.27f, paint)
                return@placed
            }

            receiver.alpha = alpha.coerceAtMost(1f)
            receiver.setImageCoords(-size / 2, -size / 2, size, size)
            receiver.draw(canvas)
        }
    }
}