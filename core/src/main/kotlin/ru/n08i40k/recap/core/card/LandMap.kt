package ru.n08i40k.recap.core.card

import java.io.ByteArrayInputStream
import java.util.Base64
import java.util.zip.InflaterInputStream
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// суша по Natural Earth 110m (общественное достояние), бит на градус широты и долготы
object LandMap {
    private const val COLUMNS = 360
    private const val ROWS = 180
    private const val ROW_BYTES = COLUMNS / 8

    private const val PACKED =
        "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" +
        "J1WvE2Jx8T+vnf8CqSdbuQ=="

    class Points(
        val latitudeSin: FloatArray,
        val latitudeCos: FloatArray,
        val longitudeSin: FloatArray,
        val longitudeCos: FloatArray,
    ) {
        val size: Int
            get() = latitudeSin.size
    }

    val points: Points by lazy { Points(unpack()) }

    // у полюсов градусы долготы уже, поэтому точки прореживаются
    private fun unpack(): List<Pair<Double, Double>> {
        val bytes = InflaterInputStream(ByteArrayInputStream(Base64.getDecoder().decode(PACKED)))
            .use { it.readBytes() }

        return (0 until ROWS).flatMap { row ->
            val latitude = Math.toRadians(89.5 - row)
            val step = (1 / cos(latitude)).roundToInt().coerceAtLeast(1)

            (0 until COLUMNS step step)
                .filter { bytes[row * ROW_BYTES + it / 8].toInt() shr (7 - it % 8) and 1 == 1 }
                .map { latitude to Math.toRadians(it - 179.5) }
        }
    }

    private fun Points(points: List<Pair<Double, Double>>) = Points(
        FloatArray(points.size) { sin(points[it].first).toFloat() },
        FloatArray(points.size) { cos(points[it].first).toFloat() },
        FloatArray(points.size) { sin(points[it].second).toFloat() },
        FloatArray(points.size) { cos(points[it].second).toFloat() }
    )
}
