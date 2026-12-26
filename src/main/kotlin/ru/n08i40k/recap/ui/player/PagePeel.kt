package ru.n08i40k.recap.ui.player

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Shader
import ru.n08i40k.recap.ui.card.withAlpha
import ru.n08i40k.recap.util.dp
import kotlin.math.hypot

// страница сгибается по прямой посередине между углом и пальцем
internal class PagePeel {
    private companion object {
        const val BLACK = 0xFF000000.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()
        const val MIN_LENGTH = 2f
    }

    private val flapPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        .apply { setShadowLayer(dp(18).toFloat(), 0f, 0f, withAlpha(BLACK, 0.45f)) }

    private val shadePaint = Paint()
    private val path = Path()

    fun draw(
        canvas: Canvas,
        width: Float,
        height: Float,
        grip: PointF,
        paper: Int,
        drawUnder: () -> Unit,
        drawPage: () -> Unit
    ) {
        val length = hypot(grip.x - width, grip.y - height)

        if (length < MIN_LENGTH) {
            drawPage()
            return
        }

        val normal = PointF((grip.x - width) / length, (grip.y - height) / length)
        val middle = PointF((grip.x + width) / 2, (grip.y + height) / 2)

        fun distanceTo(point: PointF): Float =
            (point.x - middle.x) * normal.x + (point.y - middle.y) * normal.y

        val page = listOf(PointF(0f, 0f), PointF(width, 0f), PointF(width, height), PointF(0f, height))
        val kept = cut(page) { distanceTo(it) }
        val removed = cut(page) { -distanceTo(it) }

        canvas.save()
        canvas.clipPath(pathOf(removed))
        drawUnder()
        shadePaint.shader = LinearGradient(
            middle.x,
            middle.y,
            middle.x - normal.x * dp(46),
            middle.y - normal.y * dp(46),
            withAlpha(BLACK, 0.4f),
            0,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, width, height, shadePaint)
        canvas.restore()

        canvas.save()
        canvas.clipPath(pathOf(kept))
        drawPage()
        canvas.restore()

        val flap = removed.map {
            val distance = distanceTo(it)
            PointF(it.x - 2 * distance * normal.x, it.y - 2 * distance * normal.y)
        }

        val curl = minOf(length / 2, dp(120).toFloat())

        flapPaint.shader = LinearGradient(
            middle.x,
            middle.y,
            middle.x + normal.x * curl,
            middle.y + normal.y * curl,
            intArrayOf(mixed(paper, BLACK, 0.3f), mixed(paper, WHITE, 0.5f), paper),
            floatArrayOf(0f, 0.35f, 1f),
            Shader.TileMode.CLAMP
        )

        canvas.save()
        canvas.clipRect(0f, 0f, width, height)
        canvas.drawPath(pathOf(flap), flapPaint)
        canvas.restore()
    }

    private fun mixed(from: Int, to: Int, share: Float): Int {
        fun channel(shift: Int): Int {
            val start = from shr shift and 0xFF
            return (start + ((to shr shift and 0xFF) - start) * share).toInt() shl shift
        }

        return BLACK or channel(16) or channel(8) or channel(0)
    }

    private fun cut(polygon: List<PointF>, distanceTo: (PointF) -> Float): List<PointF> = buildList {
        polygon.forEachIndexed { index, point ->
            val next = polygon[(index + 1) % polygon.size]
            val distance = distanceTo(point)
            val nextDistance = distanceTo(next)

            if (distance >= 0f)
                add(point)

            if (distance >= 0f != nextDistance >= 0f) {
                val share = distance / (distance - nextDistance)
                add(PointF(point.x + (next.x - point.x) * share, point.y + (next.y - point.y) * share))
            }
        }
    }

    private fun pathOf(points: List<PointF>): Path = path.apply {
        rewind()

        points.forEachIndexed { index, point ->
            if (index == 0)
                moveTo(point.x, point.y)
            else
                lineTo(point.x, point.y)
        }

        close()
    }
}
