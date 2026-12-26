package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import kotlin.math.exp

internal class WordPlace(
    val centerX: Float,
    val centerY: Float,
    val maxSize: Float,
    val maxWidth: Float,
    val rotation: Float,
    val countSide: Float,
)

internal class WordSticker(
    text: String,
    private val count: Int,
    private val place: WordPlace,
    val slap: Slap,
    val charge: Charge,
    color: Int,
    private val countColor: Int,
    private val die: Int,
    private val isMain: Boolean,
    private val formatCount: (Number) -> String
) {
    private companion object {
        const val LANDED_SCALE = 0.52f
        const val CHARGED_SCALE = 0.86f
        const val TREMBLE = 2.6f
        const val COUNT_SHARE = 0.44f
        const val MIN_COUNT_SIZE = 26f
    }

    private val size = minOf(
        place.maxSize,
        place.maxWidth / textPaint(100f, 0, CardFonts.display).measureText(text) * 100f
    )

    private val sticker = Sticker(listOf(text), size, color, die)
    private val countSize = maxOf(MIN_COUNT_SIZE, size * COUNT_SHARE)
    private var countValue = -1
    private var countSticker = sticker

    private fun countAt(progress: Float): Sticker {
        val value = (count * progress * progress).toInt().coerceAtLeast(1)

        if (value != countValue) {
            countValue = value
            countSticker = Sticker(listOf(formatCount(value)), countSize, countColor, die)
        }

        return countSticker
    }

    fun draw(canvas: Canvas, time: Float, tilt: Float, finale: Float) {
        if (!slap.isVisible(time))
            return

        val progress = charge.progressAt(time)
        val isCharged = time >= charge.end
        val kick = charge.kickAt(time)

        val scale = when {
            progress <= 0f -> LANDED_SCALE * slap.scaleAt(time)
            isCharged -> lerp(CHARGED_SCALE, 1f, springAt(time - charge.end + 1e-4f, 9f, 20f))
            else -> lerp(LANDED_SCALE, CHARGED_SCALE, Easing.smooth(progress)) * (1 + kick)
        }

        val tremble = if (isCharged) 0f else TREMBLE * progress * progress

        val push =
            if (time > finale && !isMain)
                0.05f * exp(-6f * (time - finale)) * noise((time - finale) * 24f + 1.4f)
            else
                0f

        val x = place.centerX + tremble * noise(time * 47f + place.centerX) + (place.centerX - 180f) * push
        val y = place.centerY + tremble * noise(time * 52f + place.centerY) + (place.centerY - 336f) * push
        val rotation = place.rotation + tremble * noise(time * 39f + size) + tilt * 1.5f

        sticker.draw(canvas, x, y, rotation, scale, slap.liftAt(time))

        if (progress > 0f)
            countAt(progress).draw(
                canvas,
                x + place.countSide * minOf(sticker.width / 2 * scale, 128f) * 0.82f,
                y + size * (if (isMain) 0.64f else 0.78f) * scale,
                -place.rotation * 0.7f,
                scale * (1 + kick)
            )
    }
}
