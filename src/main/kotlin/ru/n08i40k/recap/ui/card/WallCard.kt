package ru.n08i40k.recap.ui.card

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.view.View
import ru.n08i40k.recap.i18n.Strings
import kotlin.math.ceil
import kotlin.math.roundToInt

internal class WallCard(
    environment: CardEnvironment,
    private val cards: List<RecapCard>
) : RecapCard(environment) {
    private companion object {
        const val COLUMNS = 4
        const val WALL_LEFT = 9f
        const val WALL_TOP = 6f
        const val GAP = 7f
        const val TILE_WIDTH = (STAGE_WIDTH - WALL_LEFT * 2 - GAP * (COLUMNS - 1)) / COLUMNS
        const val WALL_HEIGHT = 586f

        const val SHOT_SCALE = 0.75f
        const val SHOT_TOP = 18f

        const val FIRST_TILE = 0.35f
        const val TILE_INTERVAL = 0.13f
        const val TILE_SECONDS = 0.6f
    }

    private class Shot(val card: RecapCard) {
        var bitmap: Bitmap? = null
        var isFinal = false

        // аватарки могут догрузиться уже после снимка
        val needsShooting: Boolean
            get() = bitmap == null || (!isFinal && card.isReady)
    }

    override val key = "wall"
    override val palette = environment.palette.plain()

    private val labels = environment.labels
    private val colors = environment.palette.sticker
    private val shots = cards.map(::Shot)
    private val rows = ceil(cards.size / COLUMNS.toFloat()).toInt().coerceAtLeast(1)
    private val tileHeight = minOf((WALL_HEIGHT - GAP * (rows - 1)) / rows, TILE_WIDTH * STAGE_HEIGHT / STAGE_WIDTH)

    private val sticker = Sticker(
        listOf(labels.periodName),
        minOf(104f, 280f / textPaint(100f, 0, CardFonts.display).measureText(labels.periodName) * 100f),
        colors.vivid,
        colors.die
    )

    private val slap = Slap(FIRST_TILE + cards.size * TILE_INTERVAL + TILE_SECONDS)

    override val settledAt = slap.landsAt + 1.2f
    override val hapticBeats =
        cards.indices.map { HapticBeat(FIRST_TILE + it * TILE_INTERVAL + TILE_SECONDS * 0.8f, 0.15f) } +
                HapticBeat(slap.landsAt, 1f, isBurst = true)

    private val note = caption(
        Strings.card_wall_note(
            labels.number(environment.report.volume.sent),
            environment.report.people.top.size
        ),
        slap.landsAt + 0.3f,
        16f
    )

    override val description = Strings.card_wall_note(
        labels.number(environment.report.volume.sent),
        environment.report.people.top.size
    ).replace("*", "")

    override val isReady: Boolean
        get() = cards.all { it.isReady }

    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val source = Rect()
    private val target = RectF()
    private val clip = Path()

    override fun attach(view: View) = Unit

    override fun detach() = shots.forEach {
        it.bitmap = null
        it.isFinal = false
    }

    // по одному снимку за кадр, чтобы полёт плиток не дёргался
    private fun takeNextShot() {
        val shot = shots.firstOrNull { it.needsShooting }
            ?: return

        shot.isFinal = shot.card.isReady
        shot.bitmap = shoot(shot.card)
    }

    private fun shoot(card: RecapCard): Bitmap {
        val bitmap = Bitmap.createBitmap(
            (STAGE_WIDTH * SHOT_SCALE).roundToInt(),
            (STAGE_HEIGHT * SHOT_SCALE).roundToInt(),
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bitmap)

        canvas.drawColor(card.palette.gradient.first())
        canvas.scale(SHOT_SCALE, SHOT_SCALE)
        canvas.translate(0f, SHOT_TOP)
        card.draw(
            canvas,
            CardFrame(
                card.settledAt,
                tilt = 0f,
                bottomBleed = 0f,
                sideBleed = 0f,
                pixelScale = SHOT_SCALE
            )
        )

        return bitmap
    }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time

        // на готовой картинке ждать следующих кадров некому
        if (time >= settledAt)
            while (shots.any { it.needsShooting })
                takeNextShot()
        else
            takeNextShot()

        shots.forEachIndexed { index, shot -> drawTile(canvas, shot, index, time, frame.tilt) }

        if (slap.isVisible(time)) {
            pen.shockwave(canvas, 180f, 296f, 320f, Span(slap.landsAt, 0.7f).at(time), palette.accent)
            sticker.draw(canvas, 180f, 296f, -6f + frame.tilt * 2f, slap.scaleAt(time), slap.liftAt(time))
        }

        note.draw(canvas, time, SIDE, 622f)
    }

    private fun drawTile(canvas: Canvas, shot: Shot, index: Int, time: Float, tilt: Float) {
        val bitmap = shot.bitmap
            ?: return

        val flight = Easing.inOut(Span(FIRST_TILE + index * TILE_INTERVAL, TILE_SECONDS).at(time))

        if (flight <= 0f)
            return

        val row = index / COLUMNS
        val inRow = minOf(COLUMNS, shots.size - row * COLUMNS)
        val rowLeft = WALL_LEFT + (COLUMNS - inRow) * (TILE_WIDTH + GAP) / 2
        val restLeft = rowLeft + index % COLUMNS * (TILE_WIDTH + GAP) + tilt * (index % 3 - 1) * 1.6f
        val restTop = WALL_TOP + row * (tileHeight + GAP)
        val left = lerp(0f, restLeft, flight)
        val top = lerp(0f, restTop, flight)
        val width = lerp(STAGE_WIDTH, TILE_WIDTH, flight)
        val height = lerp(STAGE_HEIGHT, tileHeight, flight)

        source.set(0, 0, bitmap.width, minOf(bitmap.height, (bitmap.width * height / width).roundToInt()))
        target.set(left, top, left + width, top + height)
        clip.rewind()
        clip.addRoundRect(target, 9f * flight, 9f * flight, Path.Direction.CW)

        canvas.save()
        canvas.clipPath(clip)
        bitmapPaint.alpha = ((flight * 6).coerceAtMost(1f) * 255).toInt()
        canvas.drawBitmap(bitmap, source, target, bitmapPaint)
        canvas.restore()

        pen.stroke.color = palette.surfaceHighlight
        pen.stroke.strokeWidth = 1.6f * flight
        canvas.drawRoundRect(target, 9f, 9f, pen.stroke)
    }
}