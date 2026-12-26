package ru.n08i40k.recap.ui.card.pair

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin
import ru.n08i40k.recap.ui.card.BLACK
import ru.n08i40k.recap.ui.card.CardFrame
import ru.n08i40k.recap.ui.card.Pen
import ru.n08i40k.recap.ui.card.RecapCard
import ru.n08i40k.recap.ui.card.WHITE
import ru.n08i40k.recap.ui.card.lerp
import ru.n08i40k.recap.ui.card.mix
import ru.n08i40k.recap.ui.card.scatter

internal class NightCity(
    private val myColor: Int,
    private val peerColor: Int,
    private val pen: Pen
) {
    companion object {
        const val NIGHT = 0xFF0B1026.toInt()

        private const val GROUND = 508f
        private const val STREET = 0xFF0D0B14.toInt()
        private const val LIGHT = 0xFFFFD98A.toInt()
        private const val GLASS = 0xFF2B2A3C.toInt()

        private const val WINDOW_STEP_X = 21f
        private const val WINDOW_STEP_Y = 27f
        private const val WINDOW_WIDTH = 13f
        private const val WINDOW_HEIGHT = 17f

        private val SKY = listOf(
            Sky(0f, NIGHT, 0xFF1B2350.toInt()),
            Sky(4.5f, NIGHT, 0xFF26305F.toInt()),
            Sky(6.5f, 0xFF35508F.toInt(), 0xFFF2A673.toInt()),
            Sky(8.5f, 0xFF2F6EB5.toInt(), 0xFFA9D3EE.toInt()),
            Sky(17f, 0xFF2F6EB5.toInt(), 0xFFB7D9EC.toInt()),
            Sky(20f, 0xFF3A2F68.toInt(), 0xFFE9825A.toInt()),
            Sky(22f, 0xFF111838.toInt(), 0xFF3A2C5C.toInt()),
            Sky(24f, NIGHT, 0xFF1B2350.toInt())
        )

        private val HOUSES = listOf(
            House(-34f, 92f, 404f, Roof.TANK, 0xFF3B3142.toInt()),
            House(62f, 88f, 352f, Roof.GABLE, 0xFF4A3340.toInt()),
            House(154f, 50f, 428f, Roof.FLAT, 0xFF2F3448.toInt()),
            House(208f, 92f, 368f, Roof.ANTENNA, 0xFF3E3550.toInt()),
            House(304f, 90f, 416f, Roof.GABLE, 0xFF35384A.toInt())
        )

        private const val MY_HOUSE = 1
        private const val PEER_HOUSE = 3
        private const val TALKING_FLOOR = 1
    }

    private class Sky(val hour: Float, val top: Int, val bottom: Int)

    private enum class Roof {
        FLAT,
        GABLE,
        TANK,
        ANTENNA,
    }

    private class House(val left: Float, val width: Float, val top: Float, val roof: Roof, val wall: Int) {
        val columns = ((width - 12f) / WINDOW_STEP_X).toInt()
        val floors = ((GROUND - top - 34f) / WINDOW_STEP_Y).toInt()
        private val margin = (width - columns * WINDOW_STEP_X + WINDOW_STEP_X - WINDOW_WIDTH) / 2

        fun windowX(column: Int): Float = left + margin + column * WINDOW_STEP_X

        fun windowY(floor: Int): Float = top + 16f + floor * WINDOW_STEP_Y
    }

    private val skyPaint = Paint()
    private val shape = Path()

    fun draw(canvas: Canvas, frame: CardFrame, hour: Float, isTalking: Boolean) {
        val next = SKY.indexOfFirst { it.hour > hour }.coerceAtLeast(1)
        val from = SKY[next - 1]
        val to = SKY[next]
        val blend = (hour - from.hour) / (to.hour - from.hour)
        val top = mix(from.top, to.top, blend)
        val bottom = mix(from.bottom, to.bottom, blend)
        val night = nightAt(hour)
        val left = -frame.sideBleed
        val right = RecapCard.STAGE_WIDTH + frame.sideBleed

        skyPaint.shader = LinearGradient(0f, -frame.topBleed, 0f, GROUND, top, bottom, Shader.TileMode.CLAMP)
        canvas.drawRect(left, -frame.topBleed, right, GROUND, skyPaint)

        drawStars(canvas, frame.time, night)
        drawSun(canvas, hour)
        drawMoon(canvas, hour, night)
        drawFarCity(canvas, mix(bottom, STREET, lerp(0.35f, 0.7f, night)), night, left, right)

        HOUSES.forEachIndexed { index, house -> drawHouse(canvas, house, index, hour, night, frame.time) }

        pen.box(canvas, left, GROUND, right - left, RecapCard.STAGE_HEIGHT + frame.bottomBleed - GROUND, 0f, STREET)
        pen.box(canvas, left, GROUND, right - left, 4f, 0f, 0xFF3A3648.toInt())

        drawTree(canvas, 146f, night)
        drawLamp(canvas, 205f, night)
        drawLamp(canvas, 24f, night)

        if (isTalking)
            drawMessages(canvas, frame.time)
    }

    private fun nightAt(hour: Float): Float {
        val fromMidnight = minOf(hour, 24f - hour)

        return (1 - (fromMidnight - 3.5f) / 2.5f).coerceIn(0f, 1f)
    }

    private fun drawStars(canvas: Canvas, time: Float, night: Float) {
        for (index in 0 until 80)
            pen.circle(
                canvas,
                scatter(index) * RecapCard.STAGE_WIDTH,
                -60f + scatter(index + 70) * 420f,
                0.7f + scatter(index + 5),
                WHITE,
                night * (0.55f + 0.45f * sin(time * 3f + index))
            )
    }

    private fun drawSun(canvas: Canvas, hour: Float) {
        val path = (hour - 5.5f) / 15f

        if (path !in 0f..1f)
            return

        val x = lerp(30f, 330f, path)
        val y = 450f - sin(path * PI.toFloat()) * 200f

        pen.circle(canvas, x, y, 54f, 0xFFFFE2A8.toInt(), 0.18f)
        pen.circle(canvas, x, y, 36f, 0xFFFFE2A8.toInt())
    }

    private fun drawMoon(canvas: Canvas, hour: Float, night: Float) {
        val path = ((hour + 24f - 19f) % 24f) / 11f

        if (path !in 0f..1f)
            return

        val x = lerp(330f, 60f, path)
        val y = 330f - sin(path * PI.toFloat()) * 90f
        val alpha = 0.3f + 0.7f * night

        pen.circle(canvas, x, y, 34f, 0xFFF3EEE0.toInt(), 0.1f * alpha)
        pen.circle(canvas, x, y, 21f, 0xFFF3EEE0.toInt(), alpha)
        pen.circle(canvas, x - 7f, y - 4f, 4.6f, BLACK, 0.1f * alpha)
        pen.circle(canvas, x + 6f, y + 7f, 3.4f, BLACK, 0.1f * alpha)
        pen.circle(canvas, x + 4f, y - 9f, 2.2f, BLACK, 0.1f * alpha)
    }

    private fun drawFarCity(canvas: Canvas, color: Int, night: Float, left: Float, right: Float) {
        var x = left
        var index = 0

        while (x < right) {
            val width = 34f + scatter(index + 300) * 30f
            val top = 322f + scatter(index + 340) * 64f

            pen.box(canvas, x, top, width + 0.5f, GROUND - top, 0f, color)

            for (light in 0 until 5)
                pen.box(
                    canvas,
                    x + 5f + scatter(index * 9 + light) * (width - 12f),
                    top + 8f + scatter(index * 7 + light + 50) * 80f,
                    2.4f,
                    3f,
                    0f,
                    LIGHT,
                    0.5f * night
                )

            x += width
            index++
        }
    }

    private fun drawHouse(canvas: Canvas, house: House, index: Int, hour: Float, night: Float, time: Float) {
        val wall = mix(house.wall, 0xFF14111C.toInt(), 0.62f * night)
        val trim = mix(wall, WHITE, 0.14f)
        val shade = mix(wall, BLACK, 0.28f)

        drawRoof(canvas, house, wall, trim, shade, night, time)

        pen.box(canvas, house.left, house.top, house.width, GROUND - house.top, 0f, wall)
        pen.box(canvas, house.left + house.width - 7f, house.top, 7f, GROUND - house.top, 0f, shade)
        pen.box(canvas, house.left - 3f, house.top - 4f, house.width + 6f, 6f, 1f, trim)

        for (floor in 0 until house.floors)
            for (column in 0 until house.columns)
                drawWindow(canvas, house, index, floor, column, hour, trim, shade, time)

        drawDoor(canvas, house, trim, shade, night)
    }

    private fun drawRoof(
        canvas: Canvas,
        house: House,
        wall: Int,
        trim: Int,
        shade: Int,
        night: Float,
        time: Float
    ) {
        val middle = house.left + house.width / 2

        when (house.roof) {
            Roof.FLAT -> pen.box(canvas, house.left + 8f, house.top - 14f, 18f, 12f, 1f, shade)

            Roof.GABLE -> {
                val chimneyX = house.left + house.width - 28f

                pen.box(canvas, chimneyX, house.top - 34f, 11f, 30f, 0f, shade)
                pen.box(canvas, chimneyX - 2f, house.top - 36f, 15f, 4f, 1f, trim)
                drawSmoke(canvas, chimneyX + 5f, house.top - 40f, night, time)

                shape.rewind()
                shape.moveTo(house.left - 6f, house.top - 2f)
                shape.lineTo(middle, house.top - 34f)
                shape.lineTo(house.left + house.width + 6f, house.top - 2f)
                shape.close()
                pen.shape(canvas, shape, shade)
                pen.circle(canvas, middle, house.top - 14f, 6f, trim)
                pen.circle(canvas, middle, house.top - 14f, 4f, GLASS)
            }

            Roof.TANK -> {
                val tankX = house.left + house.width - 42f

                pen.line(canvas, tankX + 4f, house.top - 4f, tankX + 6f, house.top - 18f, 2f, shade)
                pen.line(canvas, tankX + 24f, house.top - 4f, tankX + 22f, house.top - 18f, 2f, shade)
                pen.box(canvas, tankX, house.top - 40f, 28f, 23f, 2f, wall)
                pen.line(canvas, tankX + 1f, house.top - 32f, tankX + 27f, house.top - 32f, 1f, trim)
                pen.line(canvas, tankX + 1f, house.top - 25f, tankX + 27f, house.top - 25f, 1f, trim)

                shape.rewind()
                shape.moveTo(tankX - 3f, house.top - 40f)
                shape.lineTo(tankX + 14f, house.top - 52f)
                shape.lineTo(tankX + 31f, house.top - 40f)
                shape.close()
                pen.shape(canvas, shape, shade)
            }

            Roof.ANTENNA -> {
                val antennaX = house.left + 24f

                pen.line(canvas, antennaX, house.top - 4f, antennaX, house.top - 44f, 2f, shade)
                pen.line(canvas, antennaX - 9f, house.top - 38f, antennaX + 9f, house.top - 38f, 1.6f, shade)
                pen.line(canvas, antennaX - 6f, house.top - 31f, antennaX + 6f, house.top - 31f, 1.6f, shade)
                pen.circle(
                    canvas,
                    antennaX,
                    house.top - 45f,
                    2.2f,
                    0xFFFF5A4F.toInt(),
                    if (sin(time * 4f) > 0f) night else 0.2f
                )
                pen.circle(canvas, house.left + 62f, house.top - 13f, 9f, trim)
                pen.circle(canvas, house.left + 65f, house.top - 15f, 7.5f, wall)
                pen.line(canvas, house.left + 62f, house.top - 6f, house.left + 62f, house.top - 1f, 2f, shade)
            }
        }
    }

    private fun drawSmoke(canvas: Canvas, x: Float, y: Float, night: Float, time: Float) {
        for (puff in 0 until 4) {
            val age = (time * 0.35f + puff * 0.25f) % 1f

            pen.circle(
                canvas,
                x + sin(age * 5f + puff) * 5f + age * 10f,
                y - age * 34f,
                3f + age * 6f,
                WHITE,
                (1 - age) * lerp(0.35f, 0.14f, night)
            )
        }
    }

    private fun drawWindow(
        canvas: Canvas,
        house: House,
        index: Int,
        floor: Int,
        column: Int,
        hour: Float,
        trim: Int,
        shade: Int,
        time: Float
    ) {
        val x = house.windowX(column)
        val y = house.windowY(floor)
        val seed = index * 31 + floor * 7 + column

        val owner = when {
            floor != TALKING_FLOOR -> null
            index == MY_HOUSE && column == 1 -> myColor
            index == PEER_HOUSE && column == 2 -> peerColor
            else -> null
        }

        val isLit = scatter(seed) < litShareAt(hour)

        pen.box(canvas, x - 1.6f, y - 1.6f, WINDOW_WIDTH + 3.2f, WINDOW_HEIGHT + 3.2f, 1f, trim)

        when {
            owner != null -> {
                val glow = 0.22f + 0.08f * sin(time * 5f + index)

                pen.circle(canvas, x + WINDOW_WIDTH / 2, y + WINDOW_HEIGHT / 2, 21f, owner, glow)
                pen.box(canvas, x, y, WINDOW_WIDTH, WINDOW_HEIGHT, 0f, mix(owner, WHITE, 0.55f))
                drawPerson(canvas, x, y, mix(owner, BLACK, 0.6f))
            }

            isLit -> {
                pen.box(canvas, x, y, WINDOW_WIDTH, WINDOW_HEIGHT, 0f, mix(LIGHT, 0xFFFFB46A.toInt(), scatter(seed + 90)))

                if (scatter(seed + 40) < 0.4f)
                    pen.box(canvas, x, y, 4f, WINDOW_HEIGHT, 0f, 0xFFC98A55.toInt(), 0.7f)

                if (scatter(seed + 60) < 0.25f)
                    pen.circle(canvas, x + 9f, y + WINDOW_HEIGHT - 3f, 3f, 0xFF4B7A4A.toInt())
            }

            else -> {
                pen.box(canvas, x, y, WINDOW_WIDTH, WINDOW_HEIGHT, 0f, GLASS)
                pen.line(canvas, x + 2f, y + 7f, x + 6f, y + 2f, 1f, WHITE, 0.16f)
            }
        }

        if (owner == null) {
            pen.box(canvas, x + WINDOW_WIDTH / 2 - 0.6f, y, 1.2f, WINDOW_HEIGHT, 0f, trim)
            pen.box(canvas, x, y + 5.5f, WINDOW_WIDTH, 1.2f, 0f, trim)
        }

        pen.box(canvas, x - 3f, y + WINDOW_HEIGHT + 1.6f, WINDOW_WIDTH + 6f, 2.4f, 0f, trim)

        if (owner == null && scatter(seed + 120) < 0.16f)
            drawBalcony(canvas, x, y, trim, shade)
    }

    private fun drawPerson(canvas: Canvas, x: Float, y: Float, color: Int) {
        canvas.save()
        canvas.clipRect(x, y, x + WINDOW_WIDTH, y + WINDOW_HEIGHT)
        pen.circle(canvas, x + WINDOW_WIDTH / 2, y + 8.5f, 3.2f, color)
        pen.circle(canvas, x + WINDOW_WIDTH / 2, y + 18f, 6f, color)
        canvas.restore()
    }

    private fun drawBalcony(canvas: Canvas, x: Float, y: Float, trim: Int, shade: Int) {
        val top = y + WINDOW_HEIGHT - 4f

        pen.box(canvas, x - 4f, top + 8f, WINDOW_WIDTH + 8f, 2.4f, 0f, shade)
        pen.box(canvas, x - 4f, top, WINDOW_WIDTH + 8f, 1.4f, 0f, trim)

        for (bar in 0..5)
            pen.box(canvas, x - 4f + bar * 4f, top, 1f, 8f, 0f, trim)
    }

    private fun drawDoor(canvas: Canvas, house: House, trim: Int, shade: Int, night: Float) {
        val x = house.left + house.width / 2 - 8f

        pen.box(canvas, x - 2f, GROUND - 27f, 20f, 27f, 1f, trim)
        pen.box(canvas, x, GROUND - 25f, 16f, 25f, 0f, shade)
        pen.box(canvas, x + 3f, GROUND - 22f, 10f, 8f, 0f, LIGHT, 0.15f + 0.45f * night)
        pen.circle(canvas, x + 13f, GROUND - 11f, 1.1f, trim)
        pen.box(canvas, x - 5f, GROUND - 31f, 26f, 4f, 1f, shade)
    }

    private fun drawLamp(canvas: Canvas, x: Float, night: Float) {
        shape.rewind()
        shape.moveTo(x + 10f, GROUND - 47f)
        shape.lineTo(x - 10f, GROUND + 2f)
        shape.lineTo(x + 34f, GROUND + 2f)
        shape.close()
        pen.shape(canvas, shape, LIGHT, 0.16f * night)

        pen.line(canvas, x, GROUND, x, GROUND - 50f, 2.4f, 0xFF1E1B28.toInt())
        pen.line(canvas, x, GROUND - 50f, x + 11f, GROUND - 50f, 2.4f, 0xFF1E1B28.toInt())
        pen.box(canvas, x + 6f, GROUND - 50f, 10f, 4f, 2f, mix(0xFF6E6A7C.toInt(), LIGHT, night))
    }

    private fun drawTree(canvas: Canvas, x: Float, night: Float) {
        val leaves = mix(0xFF4C7B52.toInt(), 0xFF13201C.toInt(), night)

        pen.line(canvas, x, GROUND, x, GROUND - 24f, 4f, 0xFF2A2024.toInt())
        pen.circle(canvas, x - 8f, GROUND - 30f, 11f, leaves)
        pen.circle(canvas, x + 8f, GROUND - 31f, 12f, leaves)
        pen.circle(canvas, x, GROUND - 42f, 13f, leaves)
    }

    private fun drawMessages(canvas: Canvas, time: Float) {
        val mine = HOUSES[MY_HOUSE].let { it.windowX(1) to it.windowY(TALKING_FLOOR) }
        val theirs = HOUSES[PEER_HOUSE].let { it.windowX(2) to it.windowY(TALKING_FLOOR) }

        for (index in 0 until 4) {
            val phase = time * 0.9f + index * 0.25f
            val flight = phase % 1f
            val isMine = (phase.toInt() + index) % 2 == 0
            val (from, to) = if (isMine) mine to theirs else theirs to mine

            pen.box(
                canvas,
                lerp(from.first, to.first, flight) + WINDOW_WIDTH / 2 - 11f,
                lerp(from.second, to.second, flight) + 2f - sin(flight * PI.toFloat()) * 72f,
                22f,
                12f,
                6f,
                if (isMine) myColor else peerColor,
                (sin(flight * PI.toFloat()) * 1.6f).coerceAtMost(1f)
            )
        }
    }

    private fun litShareAt(hour: Float): Float =
        when {
            hour < 1f -> 0.4f
            hour < 5.5f -> 0.14f
            hour < 8f -> 0.45f
            hour < 17f -> 0f
            hour < 23f -> 0.7f
            else -> 0.55f
        }
}
