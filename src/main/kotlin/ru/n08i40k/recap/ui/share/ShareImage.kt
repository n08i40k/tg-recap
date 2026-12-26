package ru.n08i40k.recap.ui.share

import android.graphics.Bitmap
import android.graphics.Canvas
import ru.n08i40k.recap.ui.card.CardBackground
import ru.n08i40k.recap.ui.card.CardFonts
import ru.n08i40k.recap.ui.card.CardFrame
import ru.n08i40k.recap.ui.card.RecapCard
import ru.n08i40k.recap.ui.card.TextBlock

internal class ShareImage(
    val card: RecapCard,
    title: String,
    pattern: Bitmap?
) {
    companion object {
        const val WIDTH = 1080
        const val HEIGHT = 1920

        private const val STAGE_SCALE = 2.55f
        private const val STAGE_TOP = 240f
        private const val TITLE_TOP = 160f
        private const val TITLE_SIZE = 40f
        private const val TITLE_WIDTH = 960f
    }

    private val background = CardBackground(card.palette, 0, pattern)

    private val title =
        TextBlock(title, TITLE_SIZE, card.palette.secondaryText, TITLE_WIDTH, CardFonts.medium, maxLines = 1)

    fun render(width: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, width * HEIGHT / WIDTH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        canvas.scale(width / WIDTH.toFloat(), width / WIDTH.toFloat())
        background.draw(canvas, WIDTH, HEIGHT)

        canvas.save()
        canvas.translate((WIDTH - RecapCard.STAGE_WIDTH * STAGE_SCALE) / 2, STAGE_TOP)
        canvas.scale(STAGE_SCALE, STAGE_SCALE)

        val stageBottom = STAGE_TOP + RecapCard.STAGE_HEIGHT * STAGE_SCALE
        card.draw(
            canvas,
            CardFrame(
                card.settledAt,
                tilt = 0f,
                bottomBleed = (HEIGHT - stageBottom) / STAGE_SCALE,
                sideBleed = (WIDTH / STAGE_SCALE - RecapCard.STAGE_WIDTH) / 2,
                pixelScale = STAGE_SCALE * width / WIDTH,
                topBleed = STAGE_TOP / STAGE_SCALE
            )
        )
        canvas.restore()

        title.draw(canvas, (WIDTH - TITLE_WIDTH) / 2, TITLE_TOP)

        return bitmap
    }
}
