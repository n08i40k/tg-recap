package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import ru.n08i40k.recap.core.message.MessageKind
import ru.n08i40k.recap.i18n.Strings
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sin

internal class MediaCard private constructor(
    environment: CardEnvironment,
    kinds: List<Pair<MessageKind, Int>>
) : RecapCard(environment) {
    companion object {
        private const val MIN_COUNT = 50
        private const val MIN_SHARE = 0.035f

        private const val MOSAIC_TOP = 134f
        private const val MOSAIC_WIDTH = STAGE_WIDTH - 24f
        private const val MOSAIC_HEIGHT = 444f
        private const val GAP = 5f
        private const val RADIUS = 15f
        private const val SHADE_HEIGHT = 88f
        private const val MIN_WAVE_HEIGHT = 80f

        private const val SECOND_TILE = 1.2f
        private const val TILE_INTERVAL = 0.6f

        private val STICKERS = listOf("😺", "🐸", "🦊", "🐧", "🐻", "🦄")

        private val SCENES = listOf(
            0xFF8FB8D8.toInt() to 0xFF5F7F5A.toInt(),
            0xFFE8A87C.toInt() to 0xFF7C4A5C.toInt(),
            0xFFB9A3D8.toInt() to 0xFF4C4A78.toInt(),
            0xFFF0CF8A.toInt() to 0xFFA8623F.toInt(),
            0xFF9CCFBF.toInt() to 0xFF3F6A72.toInt()
        )

        private val KINDS = listOf(
            MessageKind.PHOTO,
            MessageKind.STICKER,
            MessageKind.VOICE,
            MessageKind.GIF,
            MessageKind.VIDEO,
            MessageKind.ROUND_VIDEO,
            MessageKind.FILE,
            MessageKind.MUSIC
        )

        fun create(environment: CardEnvironment): MediaCard? {
            val sent = environment.report.media.sentByKind

            return KINDS
                .map { it to (sent[it] ?: 0) }
                .filter { it.second > 0 }
                .sortedByDescending { it.second }
                .takeIf { kinds -> kinds.sumOf { it.second } >= MIN_COUNT }
                ?.let { MediaCard(environment, it) }
        }
    }

    private sealed interface Node {
        val weight: Float
    }

    private class Split(val first: Node, val second: Node, val isRow: Boolean) : Node {
        override val weight = first.weight + second.weight
    }

    private inner class Tile(
        val index: Int,
        val kind: MessageKind,
        val count: Int,
        override val weight: Float
    ) : Node {
        val startsAt = if (index == 0) 0.2f else SECOND_TILE + (index - 1) * TILE_INTERVAL

        val color = when (kind) {
            MessageKind.PHOTO -> palette.outBubble
            else -> environment.palette.companion(47.0 * (index + 1), if (index % 2 == 0) 0.52 else 0.46)
        }

        val name = when (kind) {
            MessageKind.PHOTO -> Strings.card_media_photos()
            MessageKind.STICKER -> Strings.card_media_stickers()
            MessageKind.VOICE -> Strings.card_media_voice()
            MessageKind.GIF -> Strings.card_media_gifs()
            MessageKind.VIDEO -> Strings.card_media_videos()
            MessageKind.ROUND_VIDEO -> Strings.card_media_rounds()
            MessageKind.MUSIC -> Strings.card_media_music()
            else -> Strings.card_media_files()
        }

        val numberPaint = textPaint(40f, WHITE, CardFonts.condensed)
        val namePaint = textPaint(16f, WHITE, CardFonts.regular)

        fun growthAt(time: Float): Float =
            if (index == 0)
                1f
            else
                springAt(time - startsAt, 6f, 9f).coerceIn(0f, 1.05f)
    }

    override val key = "media"
    override val palette = environment.palette.plain()

    private val labels = environment.labels
    private val total = kinds.sumOf { it.second }

    private val tiles = kinds.mapIndexed { index, (kind, count) ->
        Tile(index, kind, count, maxOf(count / total.toFloat(), MIN_SHARE))
    }

    private val mosaic = split(tiles, MOSAIC_WIDTH, MOSAIC_HEIGHT)
    private val mosaicEnd = tiles.last().startsAt + 0.6f

    override val settledAt = mosaicEnd + 1.4f
    override val hapticBeats = tiles.map { HapticBeat(it.startsAt + 0.12f, 0.5f) }

    private val title =
        title(Strings.title_media_lead(), Strings.title_media_main(), LetterMotions.squeezed)

    private val totalPaint = textPaint(34f, palette.accent, CardFonts.condensed)
        .apply { textAlign = Paint.Align.RIGHT }

    private val emojiPaint = textPaint(40f, WHITE, CardFonts.regular)
        .apply { textAlign = Paint.Align.CENTER }

    private val note = run {
        val sent = environment.report.volume.sent
        val interval = (sent / total.toFloat()).roundToInt()
        val perDay = total / environment.report.completeness.elapsedDays.coerceAtLeast(1)

        val phrases = listOfNotNull(
            interval.takeIf { it > 1 }?.let { Strings.card_media_frequency(labels.number(it)) },
            perDay.takeIf { it > 1 }?.let { Strings.card_media_per_day(labels.number(it)) },
            Strings.card_media_share(labels.percent(total / sent.toDouble())).takeIf { total < sent }
        )

        phrases
            .takeIf { it.isNotEmpty() }
            ?.let { caption(environment.phrasing.pick("media.note", it), mosaicEnd + 0.2f) }
    }

    override val description =
        tiles.joinToString { "${it.name}: ${labels.number(it.count)}" }

    private val shade = Paint().apply {
        shader = LinearGradient(0f, 0f, 0f, 1f, 0, withAlpha(BLACK, 0.66f), Shader.TileMode.CLAMP)
    }

    private val clip = Path()
    private val bounds = RectF()

    // деление по длинной стороне, чтобы плитки не вытягивались в полоски
    private fun split(tiles: List<Tile>, width: Float, height: Float): Node {
        if (tiles.size == 1)
            return tiles.single()

        val total = tiles.sumOf { it.weight.toDouble() }.toFloat()

        val cut = (1 until tiles.size).minBy { size ->
            abs(tiles.take(size).sumOf { it.weight.toDouble() }.toFloat() - total / 2)
        }

        val first = tiles.take(cut)
        val share = first.sumOf { it.weight.toDouble() }.toFloat() / total
        val isRow = width > height * 0.85f

        return if (isRow)
            Split(
                split(first, width * share, height),
                split(tiles.drop(cut), width * (1 - share), height),
                isRow = true
            )
        else
            Split(
                split(first, width, height * share),
                split(tiles.drop(cut), width, height * (1 - share)),
                isRow = false
            )
    }

    private fun weightAt(node: Node, time: Float): Float =
        when (node) {
            is Tile -> node.weight * node.growthAt(time)
            is Split -> weightAt(node.first, time) + weightAt(node.second, time)
        }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time

        title.draw(canvas, time)

        val counted = tiles.sumOf {
            it.count * Easing.outCubic(Span(it.startsAt, 0.8f).at(time)).toDouble()
        }
        canvas.drawText(labels.number(counted.roundToInt()), STAGE_WIDTH - SIDE, 24f, totalPaint)

        val zoom = Easing.outCubic(Span(0.15f, 0.6f).at(time))

        canvas.placed(180f, MOSAIC_TOP + MOSAIC_HEIGHT / 2, scaleX = lerp(0.8f, 1f, zoom)) {
            drawNode(
                canvas,
                mosaic,
                -MOSAIC_WIDTH / 2,
                -MOSAIC_HEIGHT / 2,
                MOSAIC_WIDTH,
                MOSAIC_HEIGHT,
                time,
                zoom
            )
        }

        note?.draw(canvas, time, SIDE, 616f)
    }

    private fun drawNode(
        canvas: Canvas,
        node: Node,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        time: Float,
        alpha: Float
    ) {
        if (width < 2f || height < 2f)
            return

        if (node is Tile) {
            drawTile(canvas, node, left, top, width, height, time, alpha)
            return
        }

        val split = node as Split
        val second = weightAt(split.second, time)
        val share = second / (weightAt(split.first, time) + second).coerceAtLeast(1e-4f)
        val gap = GAP * (share * 20).coerceAtMost(1f)

        if (split.isRow) {
            val secondWidth = (width - gap) * share

            drawNode(canvas, split.first, left, top, width - gap - secondWidth, height, time, alpha)
            drawNode(
                canvas,
                split.second,
                left + width - secondWidth,
                top,
                secondWidth,
                height,
                time,
                alpha
            )
        } else {
            val secondHeight = (height - gap) * share

            drawNode(canvas, split.first, left, top, width, height - gap - secondHeight, time, alpha)
            drawNode(
                canvas,
                split.second,
                left,
                top + height - secondHeight,
                width,
                secondHeight,
                time,
                alpha
            )
        }
    }

    private fun drawTile(
        canvas: Canvas,
        tile: Tile,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        time: Float,
        alpha: Float
    ) {
        bounds.set(left, top, left + width, top + height)
        clip.rewind()
        clip.addRoundRect(bounds, RADIUS, RADIUS, Path.Direction.CW)

        canvas.save()
        canvas.clipPath(clip)
        pen.box(canvas, left, top, width, height, 0f, tile.color, alpha)

        when (tile.kind) {
            MessageKind.PHOTO -> drawPhotos(canvas, left, top, width, height, time)
            MessageKind.STICKER -> drawStickers(canvas, left, top, width, height, time)
            MessageKind.VOICE, MessageKind.MUSIC -> drawSound(canvas, left, top, width, height, time)
            MessageKind.GIF -> drawGif(canvas, left, top, width, height, time)
            MessageKind.VIDEO -> drawVideo(canvas, left, top, width, height, time)
            MessageKind.ROUND_VIDEO -> drawRounds(canvas, left, top, width, height, time)
            else -> drawFiles(canvas, left, top, width, height)
        }

        drawTileLabel(canvas, tile, left, top, width, height, time)
        canvas.restore()
    }

    private fun drawTileLabel(
        canvas: Canvas,
        tile: Tile,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        time: Float
    ) {
        val number = labels.number(
            (tile.count * Easing.outCubic(Span(tile.startsAt, 0.9f).at(time))).roundToInt()
        )

        canvas.placed(left, top + height - SHADE_HEIGHT, scaleX = width, scaleY = SHADE_HEIGHT) {
            canvas.drawRect(0f, 0f, 1f, 1f, shade)
        }

        val size = minOf(52f, height * 0.42f, width * 0.36f).coerceAtLeast(18f)
        val hasName = height > 46f && width > 62f

        tile.numberPaint.textSize = size
        tile.namePaint.textSize = (size * 0.42f).coerceIn(12.5f, 19f)

        val padding = if (width > 90f) 13f else 9f
        val numberWidth = tile.numberPaint.measureText(number)

        if (numberWidth > width - padding * 2)
            tile.numberPaint.textSize = size * (width - padding * 2) / numberWidth

        val nameBaseline = top + height - padding

        if (hasName)
            canvas.drawText(tile.name, left + padding, nameBaseline, tile.namePaint)

        val numberBaseline =
            if (hasName)
                nameBaseline - tile.namePaint.textSize - 3f
            else
                nameBaseline

        canvas.drawText(number, left + padding, numberBaseline, tile.numberPaint)
    }

    private fun drawScene(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        index: Int
    ) {
        val (sky, hills) = SCENES[index % SCENES.size]
        val sunX = left + width * (0.25f + 0.5f * scatter(index + 4))
        val peak = 0.4f + 0.14f * scatter(index)

        pen.box(canvas, left, top, width, height, 0f, sky)
        pen.circle(canvas, sunX, top + height * 0.3f, height * 0.12f, 0xFFFFF8E0.toInt())

        val hill = Path().apply {
            moveTo(left, top + height)
            lineTo(left, top + height * 0.76f)
            lineTo(left + width * 0.36f, top + height * peak)
            lineTo(left + width * 0.62f, top + height * 0.74f)
            lineTo(left + width * 0.82f, top + height * 0.56f)
            lineTo(left + width, top + height * 0.78f)
            lineTo(left + width, top + height)
            close()
        }

        pen.shape(canvas, hill, hills)
    }

    private fun drawPhotos(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        time: Float
    ) {
        val columns = ceil(width / 60f).toInt().coerceIn(2, 6)
        val size = width / columns
        val rows = ceil(height / size).toInt()

        for (row in 0 until rows) {
            for (column in 0 until columns) {
                val index = row * columns + column
                val life = time * 0.35f + scatter(index) * 6
                val phase = life - life.toInt()
                val flip = if (phase < 0.08f) abs(1 - phase / 0.04f) else 1f
                val scene = index * 7 + life.toInt() + if (phase > 0.04f) 1 else 0

                canvas.placed(
                    left + column * size + size / 2,
                    top + height - (row + 0.5f) * size,
                    scaleX = flip.coerceAtLeast(0.02f),
                    scaleY = 1f
                ) { drawScene(canvas, -size / 2, -size / 2, size - 1f, size - 1f, scene) }
            }
        }
    }

    private fun drawEmoji(canvas: Canvas, emoji: String, x: Float, y: Float, rotation: Float) =
        canvas.placed(x, y, rotation) { canvas.drawText(emoji, 0f, 14f, emojiPaint) }

    private fun drawStickers(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        time: Float
    ) {
        val columns = (width / 54f).toInt().coerceAtLeast(1)
        val step = width / columns

        for (index in 0 until columns * ceil(height / 52f).toInt()) {
            val column = index % columns

            drawEmoji(
                canvas,
                STICKERS[index % STICKERS.size],
                left + (column + 0.5f) * step,
                top + 30f + index / columns * 52f + column % 2 * 8f,
                sin(time * 3 + index * 1.7f) * 9f
            )
        }
    }

    private fun drawSound(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        time: Float
    ) {
        if (height < MIN_WAVE_HEIGHT)
            return

        val bars = (width / 6.4f).toInt()
        val played = time * 0.3f % 1f * bars

        for (bar in 0 until bars) {
            val volume = (0.12f + 0.62f * abs(noise(bar * 1.9f))) * minOf(height * 0.8f, 130f)

            pen.box(
                canvas,
                left + 4f + bar * 6.4f,
                top + height * 0.36f - volume / 2,
                3.8f,
                volume,
                1.9f,
                WHITE,
                if (bar < played) 0.95f else 0.4f
            )
        }
    }

    private fun drawGif(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        time: Float
    ) {
        val frame = (time * 6).toInt() % 4
        val jump = floatArrayOf(0f, 11f, 2f, -2f)[frame]
        val turn = floatArrayOf(0f, -12f, 6f, 3f)[frame]
        val cats = (width / 58f).toInt().coerceAtLeast(1)

        for (cat in 0 until cats)
            drawEmoji(canvas, "🐈", left + (cat + 0.5f) * width / cats, top + height * 0.38f - jump, turn)
    }

    private fun drawVideo(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        time: Float
    ) {
        drawScene(canvas, left - 10f - time * 8 % 20, top, width + 34f, height, 1)
        pen.box(canvas, left + 8f, top + 8f, width - 16f, 3f, 1.5f, WHITE, 0.4f)
        pen.box(canvas, left + 8f, top + 8f, (width - 16f) * (time * 0.2f % 1f), 3f, 1.5f, WHITE)
    }

    private fun drawRounds(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        time: Float
    ) {
        val radius = minOf(width, height) * 0.34f
        val centerX = left + width / 2
        val centerY = top + height * 0.42f

        pen.circle(canvas, centerX, centerY, radius * (1.1f + 0.05f * noise(time * 5)), WHITE, 0.22f)
        pen.circle(canvas, centerX, centerY, radius * 0.92f, WHITE, 0.3f)
        pen.stroke.color = WHITE
        pen.stroke.strokeWidth = 3f
        canvas.drawArc(
            centerX - radius,
            centerY - radius,
            centerX + radius,
            centerY + radius,
            -90f,
            time * 0.2f % 1f * 360f,
            false,
            pen.stroke
        )
    }

    private fun drawFiles(canvas: Canvas, left: Float, top: Float, width: Float, height: Float) {
        for (sheet in 2 downTo 0) {
            val size = minOf(width, height) * 0.42f
            val x = left + width / 2 - size * 0.4f + sheet * 6f
            val y = top + height * 0.16f - sheet * 5f

            pen.box(canvas, x, y, size * 0.8f, size, 4f, WHITE, 0.35f + 0.25f * (2 - sheet))
        }
    }
}