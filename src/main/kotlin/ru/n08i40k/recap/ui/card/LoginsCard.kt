package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import ru.n08i40k.recap.core.account.GeoPoint
import ru.n08i40k.recap.core.account.LoginCountry
import ru.n08i40k.recap.core.account.LoginGeography
import ru.n08i40k.recap.core.card.LandMap
import ru.n08i40k.recap.i18n.Strings
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

internal class LoginsCard private constructor(
    environment: CardEnvironment,
    private val countries: List<LoginCountry>
) : RecapCard(environment) {
    companion object {
        private const val MIN_COUNTRIES = 2
        private const val MAX_FLAGS = 5
        private const val MAX_NAMED = 3

        private const val APPROACH_START = 0.2f
        private const val APPROACH_SECONDS = 3.3f
        private const val PINS_AT = 3.2f
        private const val FLIGHT_AT = 4f
        private const val FLIGHT_SECONDS = 1.3f

        private const val FAR_RADIUS = 140f
        private const val NEAR_RADIUS = 330f
        private const val FAR_CENTER_Y = 318f
        private const val VIEW_CENTER_Y = 300f

        private const val DEPTH_LEVELS = 3

        fun create(environment: CardEnvironment): LoginsCard? =
            LoginGeography.countries(environment.report.logins)
                .takeIf { it.size >= MIN_COUNTRIES }
                ?.let { LoginsCard(environment, it) }
    }

    private class Projected(val x: Float, val y: Float, val depth: Float)

    private inner class Globe(time: Float) {
        private val approach = Easing.inOut(Span(APPROACH_START, APPROACH_SECONDS).at(time))
        private val spin = Easing.outCubic(Span(APPROACH_START, APPROACH_SECONDS).at(time))

        val zoom = approach
        val radius = lerp(FAR_RADIUS, nearRadius, approach)
        private val turn = Math.toRadians(lerp(targetLongitude - 190f, targetLongitude, spin).toDouble()).toFloat()
        private val pitch = lerp(0.45f, nearPitch, approach)

        private val sinTurn = sin(turn)
        private val cosTurn = cos(turn)
        private val sinPitch = sin(pitch)
        private val cosPitch = cos(pitch)

        val centerX = STAGE_WIDTH / 2
        val centerY = lerp(FAR_CENTER_Y, nearCenterY, approach)

        fun project(point: GeoPoint, height: Float = 1f): Projected {
            val latitude = Math.toRadians(point.latitude).toFloat()
            val longitude = Math.toRadians(point.longitude).toFloat()

            return project(sin(latitude), cos(latitude), sin(longitude), cos(longitude), height)
        }

        fun project(
            latitudeSin: Float,
            latitudeCos: Float,
            longitudeSin: Float,
            longitudeCos: Float,
            height: Float
        ): Projected {
            val across = latitudeCos * (longitudeSin * cosTurn - longitudeCos * sinTurn)
            val along = latitudeCos * (longitudeCos * cosTurn + longitudeSin * sinTurn)

            return Projected(
                centerX + across * radius * height,
                centerY - (latitudeSin * cosPitch - along * sinPitch) * radius * height,
                latitudeSin * sinPitch + along * cosPitch
            )
        }

        fun drawLand(canvas: Canvas) {
            val points = LandMap.points
            val counts = IntArray(DEPTH_LEVELS)

            for (index in 0 until points.size) {
                val longitudeSin = points.longitudeSin[index]
                val longitudeCos = points.longitudeCos[index]
                val latitudeCos = points.latitudeCos[index]
                val latitudeSin = points.latitudeSin[index]

                val along = latitudeCos * (longitudeCos * cosTurn + longitudeSin * sinTurn)
                val depth = latitudeSin * sinPitch + along * cosPitch

                if (depth < 0.03f)
                    continue

                val x = centerX + latitudeCos * (longitudeSin * cosTurn - longitudeCos * sinTurn) * radius
                val y = centerY - (latitudeSin * cosPitch - along * sinPitch) * radius

                if (x < -40f || x > STAGE_WIDTH + 40f || y > STAGE_HEIGHT)
                    continue

                val level = (depth * DEPTH_LEVELS).toInt().coerceAtMost(DEPTH_LEVELS - 1)
                val position = counts[level]

                buffers[level][position] = x
                buffers[level][position + 1] = y
                counts[level] = position + 2
            }

            dots.strokeWidth = lerp(1.7f, 4f, zoom)

            for (level in 0 until DEPTH_LEVELS) {
                dots.color = withAlpha(palette.accent, 0.38f + 0.31f * level)
                canvas.drawPoints(buffers[level], 0, counts[level], dots)
            }
        }
    }

    override val key = "logins"
    override val palette = environment.palette.plain()

    private val labels = environment.labels
    private val trip = LoginGeography.instantTrip(environment.report.logins)

    override val settledAt = if (trip != null) FLIGHT_AT + FLIGHT_SECONDS + 1.9f else PINS_AT + 1.6f
    override val hapticBeats =
        if (trip != null)
            listOf(HapticBeat(FLIGHT_AT, 0.4f), HapticBeat(FLIGHT_AT + FLIGHT_SECONDS, 1f))
        else
            listOf(HapticBeat(PINS_AT, 0.6f))

    private val focus = trip?.let { listOf(it.from.point, it.to.point) } ?: listOf(countries.first().point)
    private val targetLongitude = middleLongitude(focus)
    private val targetLatitude = focus.map { it.latitude }.average().toFloat()

    // далёкие страны помещаются в кадр, только если шар дальше
    private val nearRadius = run {
        val distance = focus.first().distanceKm(focus.last())

        lerp(NEAR_RADIUS, FAR_RADIUS + 10f, ((distance - 2500) / 5500).toFloat().coerceIn(0f, 1f))
    }

    private val nearPitch = Math.toRadians(targetLatitude.toDouble()).toFloat() * if (nearRadius > 200f) 0.4f else 0.6f

    private val nearCenterY = run {
        val tilt = Math.toRadians(targetLatitude.toDouble()).toFloat() - nearPitch

        VIEW_CENTER_Y + sin(tilt) * nearRadius
    }

    private val buffers = List(DEPTH_LEVELS) { FloatArray(LandMap.points.size * 2) }

    private val dots = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val ocean = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            -0.3f,
            -0.6f,
            1.6f,
            palette.surfaceHighlight,
            palette.gradient.first(),
            Shader.TileMode.CLAMP
        )
    }

    private val title = title(
        Strings.title_logins_lead(),
        Strings.title_logins_main(countries.size),
        LetterMotions.flown
    )

    private val flags = countries.take(MAX_FLAGS).map {
        Label(flagOf(it.code), 24f, palette.text, CardFonts.regular) to Label(
            it.logins.toString(),
            24f,
            palette.text
        )
    }

    private val pins = countries.map {
        Label(nameOf(it), 21f, palette.text, align = Paint.Align.CENTER, maxWidth = 150f)
    }

    private val notes = trip
        ?.let {
            listOf(
                caption(
                    Strings.card_logins_trip(nameOf(it.from), labels.duration(it.seconds), nameOf(it.to)),
                    FLIGHT_AT + FLIGHT_SECONDS + 0.2f,
                    17f
                ),
                caption(
                    environment.phrasing.pick("logins.vpn", Strings.card_logins_vpn()),
                    FLIGHT_AT + FLIGHT_SECONDS + 0.9f,
                    14.5f
                )
            )
        }
        ?: listOf(caption(Strings.card_logins_most(nameOf(countries.first())), PINS_AT + 0.5f, 17f))

    private val plane = Path().apply {
        moveTo(18f, 0f)
        lineTo(-14f, -13f)
        lineTo(-6f, 0f)
        lineTo(-14f, 13f)
        close()
    }

    override val description =
        "${Strings.title_logins_lead()} ${Strings.title_logins_main(countries.size)}: " +
                countries.joinToString { "${nameOf(it)}, ${it.logins}" }

    private fun nameOf(country: LoginCountry): String =
        labels.country(country.code)

    // флаг складывается из двух букв кода страны
    private fun flagOf(code: String): String =
        code.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")

    private fun middleLongitude(points: List<GeoPoint>): Float {
        val x = points.sumOf { cos(Math.toRadians(it.longitude)) }
        val y = points.sumOf { sin(Math.toRadians(it.longitude)) }

        return Math.toDegrees(atan2(y, x)).toFloat()
    }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time
        val globe = Globe(time)

        drawGlobe(canvas, globe, frame)
        drawPins(canvas, globe, time)

        if (trip != null)
            drawFlight(canvas, globe, trip.from.point, trip.to.point, time)

        title.draw(canvas, time)
        drawFlags(canvas, time)

        var baseline = 566f

        for (note in notes) {
            note.draw(canvas, time, SIDE, baseline)
            baseline += note.height + 16f
        }
    }

    private fun drawGlobe(canvas: Canvas, globe: Globe, frame: CardFrame) {
        for (halo in 1..3)
            pen.circle(
                canvas,
                globe.centerX,
                globe.centerY,
                globe.radius + halo * 9f,
                palette.accent,
                0.07f
            )

        canvas.placed(globe.centerX, globe.centerY, scaleX = globe.radius) {
            canvas.drawCircle(0f, 0f, 1f, ocean)
        }

        globe.drawLand(canvas)

        val height = STAGE_HEIGHT + frame.bottomBleed
        val fadeTop = 440f

        for (step in 0 until 24)
            pen.box(
                canvas,
                -frame.sideBleed,
                fadeTop + step * 4f,
                STAGE_WIDTH + frame.sideBleed * 2,
                4.5f,
                0f,
                palette.gradient.first(),
                globe.zoom * (step + 1) / 24f
            )

        pen.box(
            canvas,
            -frame.sideBleed,
            fadeTop + 96f,
            STAGE_WIDTH + frame.sideBleed * 2,
            height - fadeTop - 96f,
            0f,
            palette.gradient.first(),
            globe.zoom
        )
    }

    private fun drawPins(canvas: Canvas, globe: Globe, time: Float) =
        countries.forEachIndexed { index, country ->
            val isFocused = trip != null && (country.code == trip.from.code || country.code == trip.to.code)

            val appearsAt = when {
                trip != null && country.code == trip.to.code -> FLIGHT_AT + FLIGHT_SECONDS
                else -> PINS_AT + index * 0.12f
            }

            val pin = globe.project(country.point)
            val pop = springAt(time - appearsAt, 8f, 14f)

            if (pop <= 0f || pin.depth < 0.1f || pin.y > 470f || pin.y < 110f)
                return@forEachIndexed

            if (isFocused || (trip == null && index < MAX_NAMED)) {
                pen.shockwave(canvas, pin.x, pin.y, 60f, (time - appearsAt) / 0.7f, palette.text)
                pen.circle(canvas, pin.x, pin.y, 11f * pop, palette.outBubble)
                pen.circle(canvas, pin.x, pin.y, 4.5f * pop, palette.onOutBubble)

                val isAbove = if (trip != null) country.code == trip.to.code else index % 2 == 1
                val x = pin.x.coerceIn(70f, STAGE_WIDTH - 70f)

                val baseline = pin.y + if (isAbove) -22f else 36f
                val alpha = Span(appearsAt, 0.2f).at(time)
                val plateWidth = pins[index].width + 18f

                pen.box(
                    canvas,
                    x - plateWidth / 2,
                    baseline - 20f,
                    plateWidth,
                    27f,
                    9f,
                    palette.surface,
                    alpha
                )
                pins[index].draw(canvas, x, baseline, alpha)
            } else {
                pen.circle(canvas, pin.x, pin.y, 6f * pop, palette.text)
            }
        }

    private fun drawFlight(canvas: Canvas, globe: Globe, from: GeoPoint, to: GeoPoint, time: Float) {
        val progress = Easing.inOut(Span(FLIGHT_AT, FLIGHT_SECONDS).at(time))

        if (progress <= 0f)
            return

        fun pointAt(share: Float): Projected {
            val lift = sin(share * PI.toFloat())
            val longitudeStep = ((to.longitude - from.longitude + 540) % 360) - 180

            return globe.project(
                GeoPoint(
                    lerp(from.latitude.toFloat(), to.latitude.toFloat(), share) + lift * 2.0,
                    from.longitude + longitudeStep * share
                ),
                1 + 0.2f * lift
            )
        }

        val dotsCount = 26

        for (dot in 0..(dotsCount * progress).toInt()) {
            val point = pointAt(dot / dotsCount.toFloat())
            pen.circle(canvas, point.x, point.y, 1.9f, palette.text)
        }

        if (progress >= 1f)
            return

        val now = pointAt(progress)
        val before = pointAt((progress - 0.02f).coerceAtLeast(0f))
        val heading = Math.toDegrees(atan2(now.y - before.y, now.x - before.x).toDouble()).toFloat()

        canvas.placed(now.x, now.y, heading, 1.15f) { pen.shape(canvas, plane, palette.text) }
    }

    private fun drawFlags(canvas: Canvas, time: Float) =
        flags.forEachIndexed { index, (flag, count) ->
            val x = SIDE + index * 64f
            val pop = springAt(time - 0.6f - index * 0.12f, 8f, 14f)

            canvas.placed(x, 114f, scaleX = pop) {
                flag.draw(canvas, 0f, 0f)
                count.draw(canvas, flag.width + 5f, 0f)
            }
        }
}