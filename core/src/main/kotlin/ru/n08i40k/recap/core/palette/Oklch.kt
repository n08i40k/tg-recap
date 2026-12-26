package ru.n08i40k.recap.core.palette

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

data class Oklch(
    val lightness: Double,
    val chroma: Double,
    val hue: Double,
) {
    companion object {
        private const val CHROMA_STEP = 0.004

        fun of(argb: Int): Oklch {
            val red = toLinear(argb shr 16 and 0xFF)
            val green = toLinear(argb shr 8 and 0xFF)
            val blue = toLinear(argb and 0xFF)

            val l = cbrt(0.4122214708 * red + 0.5363325363 * green + 0.0514459929 * blue)
            val m = cbrt(0.2119034982 * red + 0.6806995451 * green + 0.1073969566 * blue)
            val s = cbrt(0.0883024619 * red + 0.2817188376 * green + 0.6299787005 * blue)

            val a = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s
            val b = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s

            return Oklch(
                0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s,
                hypot(a, b),
                atan2(b, a) * 180 / PI
            )
        }

        private fun toLinear(channel: Int): Double {
            val value = channel / 255.0

            return if (value <= 0.04045)
                value / 12.92
            else
                ((value + 0.055) / 1.055).pow(2.4)
        }

        private fun toChannel(linear: Double): Int {
            val value =
                if (linear <= 0.0031308)
                    linear * 12.92
                else
                    1.055 * linear.pow(1 / 2.4) - 0.055

            return (value * 255).roundToInt().coerceIn(0, 255)
        }

        fun luminance(argb: Int): Double =
            0.2126 * toLinear(argb shr 16 and 0xFF) +
                    0.7152 * toLinear(argb shr 8 and 0xFF) +
                    0.0722 * toLinear(argb and 0xFF)

        fun contrast(first: Int, second: Int): Double {
            val lighter = maxOf(luminance(first), luminance(second))
            val darker = minOf(luminance(first), luminance(second))

            return (lighter + 0.05) / (darker + 0.05)
        }
    }

    // цвет вне sRGB теряет насыщенность, но сохраняет светлоту и оттенок
    fun toArgb(): Int {
        var chroma = chroma

        while (true) {
            val channels = toLinearRgb(chroma)

            if (chroma <= 0 || channels.all { it in -0.0005..1.0005 }) {
                return 0xFF shl 24 or
                        (toChannel(channels[0]) shl 16) or
                        (toChannel(channels[1]) shl 8) or
                        toChannel(channels[2])
            }

            chroma = (chroma - CHROMA_STEP).coerceAtLeast(0.0)
        }
    }

    private fun toLinearRgb(chroma: Double): DoubleArray {
        val a = chroma * cos(hue * PI / 180)
        val b = chroma * sin(hue * PI / 180)

        val l = (lightness + 0.3963377774 * a + 0.2158037573 * b).pow(3)
        val m = (lightness - 0.1055613458 * a - 0.0638541728 * b).pow(3)
        val s = (lightness - 0.0894841775 * a - 1.2914855480 * b).pow(3)

        return doubleArrayOf(
            4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
            -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
            -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s
        )
    }
}
